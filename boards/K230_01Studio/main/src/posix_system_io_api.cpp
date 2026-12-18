
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <fcntl.h>
#include <dirent.h>
#include <errno.h>
#include <sys/stat.h>
#include <pthread.h>
#include "flint.h"
#include "flint_common.h"
#include "flint_system_api.h"

using namespace FlintAPI::IO;

/* Base path where FlintOS filesystem resides on the SD card (or via FLINTOS_ROOT env) */
static const char *getFlintOSRoot(void) {
    const char *env = getenv("FLINTOS_ROOT");
    return (env && env[0]) ? env : "/sdcard/flintos";
}

/* Build a full host path from a FlintOS path.  Returns false when the result
 * does not fit, so callers never operate on a silently truncated path. */
static bool buildFullPath(const char *flintPath, char *out, uint32_t outLen) {
    int n;
    if (flintPath[0] == '/') {
        /* /mnt/sd0 and /mnt/sd0/... map to the SD card root. */
        if (strncmp(flintPath, "/mnt/sd0", 8) == 0 && (flintPath[8] == '\0' || flintPath[8] == '/'))
            n = snprintf(out, outLen, "/sdcard%s", flintPath + 8);
        else
            n = snprintf(out, outLen, "%s%s", getFlintOSRoot(), flintPath);
    }
    else
        n = snprintf(out, outLen, "%s/%s", getFlintOSRoot(), flintPath);
    return n > 0 && (uint32_t)n < outLen;
}

static FileResult errnoToResult(void) {
    switch (errno) {
        case ENOENT:  return FILE_RESULT_NO_PATH;
        case EACCES:  return FILE_RESULT_DENIED;
        case EEXIST:  return FILE_RESULT_EXIST;
        case EROFS:   return FILE_RESULT_WRITE_PROTECTED;
        case EBUSY:   return FILE_RESULT_BUSY;
        case EMFILE:  return FILE_RESULT_TOO_MANY_OPEN_FILES;
        default:      return FILE_RESULT_ERR;
    }
}

static void fillInfo(FileInfo *fileInfo, const char *name, const struct stat *st) {
    fileInfo->attribute = 0;
    if (st != NULL) {
        if (S_ISDIR(st->st_mode))
            fileInfo->directory = 1;
        if (!(st->st_mode & S_IWUSR))
            fileInfo->readOnly = 1;
        fileInfo->size = fileInfo->directory ? 0 : (uint32_t)st->st_size;
        fileInfo->time = (uint64_t)st->st_mtime;
    }
    else {
        fileInfo->size = 0;
        fileInfo->time = 0;
    }
    strncpy(fileInfo->name, name, FILE_NAME_BUFF_SIZE - 1);
    fileInfo->name[FILE_NAME_BUFF_SIZE - 1] = '\0';
}

FileResult FlintAPI::IO::finfo(const char *fileName, FileInfo *fileInfo) {
    char fullPath[FILE_NAME_BUFF_SIZE];
    if (!buildFullPath(fileName, fullPath, sizeof(fullPath))) return FILE_RESULT_ERR;

    struct stat st;
    if (stat(fullPath, &st) != 0)
        return errnoToResult();

    if (fileInfo != NULL) {
        const char *name = strrchr(fileName, '/');
        fillInfo(fileInfo, name ? name + 1 : fileName, &st);
    }
    return FILE_RESULT_OK;
}

/*
 * Read-only file buffering and jar cache.
 *
 * An ::fopen() on the K230 FAT volume can take hundreds of milliseconds and
 * runs under the VM lock, so files opened read-only are read into memory in
 * one go, and jars are additionally kept in a cache that later read-only
 * opens are served from without touching FAT.  Buffers are reference counted
 * by open handles; cached jars are dropped as soon as the jar is modified
 * through this API (write open, remove, rename), so a reinstalled or
 * debugger-uploaded jar is picked up on its next open.
 */
#define K230_JAR_CACHE_MAX          16
#define K230_JAR_CACHE_FILE_MAX     (8u * 1024u * 1024u)

struct JarCacheEntry {
    char path[FILE_NAME_BUFF_SIZE];
    uint8_t *buf;
    uint32_t size;
    uint32_t refs;   /* open handles using buf */
    bool stale;      /* evicted from the table, freed when refs drops to 0 */
};

static JarCacheEntry *jarCache[K230_JAR_CACHE_MAX];
static pthread_mutex_t jarCacheMutex = PTHREAD_MUTEX_INITIALIZER;

struct K230File {
    FILE *fp;
    JarCacheEntry *jar;  /* non-NULL when served from a memory buffer */
    uint32_t pos;
    char *writtenJar;    /* jar opened for writing: invalidated again on close */
};

static bool isJar(const char *path) {
    size_t len = strlen(path);
    return len >= 4 && strcmp(path + len - 4, ".jar") == 0;
}

static void jarRelease(JarCacheEntry *e) {
    /* Caller holds jarCacheMutex. */
    if (--e->refs == 0 && e->stale) {
        ::free(e->buf);
        ::free(e);
    }
}

static K230File *jarOpenCached(const char *fullPath) {
    K230File *kf = NULL;
    pthread_mutex_lock(&jarCacheMutex);
    for (int i = 0; i < K230_JAR_CACHE_MAX; i++) {
        JarCacheEntry *e = jarCache[i];
        if (e != NULL && strcmp(e->path, fullPath) == 0) {
            kf = (K230File *)::malloc(sizeof(K230File));
            if (kf != NULL) {
                kf->fp = NULL;
                kf->jar = e;
                kf->pos = 0;
                kf->writtenJar = NULL;
                e->refs++;
            }
            break;
        }
    }
    pthread_mutex_unlock(&jarCacheMutex);
    return kf;
}

/* Reads the whole file into memory and, for jars, publishes it in the cache.
 * Returns NULL (and leaves fp open at offset 0) when the file cannot be
 * buffered. */
static K230File *loadWhole(FILE *fp, const char *fullPath, bool cache) {
    struct stat st;
    if (::fstat(fileno(fp), &st) != 0 || !S_ISREG(st.st_mode) ||
        st.st_size <= 0 || (uint64_t)st.st_size > K230_JAR_CACHE_FILE_MAX)
        return NULL;

    uint32_t size = (uint32_t)st.st_size;
    JarCacheEntry *e = (JarCacheEntry *)::malloc(sizeof(JarCacheEntry));
    uint8_t *buf = (uint8_t *)::malloc(size);
    K230File *kf = (K230File *)::malloc(sizeof(K230File));
    if (e == NULL || buf == NULL || kf == NULL || ::fread(buf, 1, size, fp) != size) {
        ::free(e);
        ::free(buf);
        ::free(kf);
        ::fseek(fp, 0, SEEK_SET);
        return NULL;
    }
    strcpy(e->path, fullPath);
    e->buf = buf;
    e->size = size;
    e->refs = 1;
    e->stale = true;
    kf->fp = NULL;
    kf->jar = e;
    kf->pos = 0;
    kf->writtenJar = NULL;

    if (cache) {
        pthread_mutex_lock(&jarCacheMutex);
        for (int i = 0; i < K230_JAR_CACHE_MAX; i++) {
            if (jarCache[i] == NULL) {
                jarCache[i] = e;
                e->stale = false;
                break;
            }
        }
        pthread_mutex_unlock(&jarCacheMutex);
    }
    /* An uncached buffer (or a full table) is freed when this handle closes. */
    ::fclose(fp);
    return kf;
}

static void jarInvalidate(const char *fullPath) {
    pthread_mutex_lock(&jarCacheMutex);
    for (int i = 0; i < K230_JAR_CACHE_MAX; i++) {
        JarCacheEntry *e = jarCache[i];
        if (e != NULL && strcmp(e->path, fullPath) == 0) {
            jarCache[i] = NULL;
            e->stale = true;
            if (e->refs == 0) {
                ::free(e->buf);
                ::free(e);
            }
        }
    }
    pthread_mutex_unlock(&jarCacheMutex);
}

static FileHandle wrapFile(FILE *fp, const char *writtenJar) {
    if (fp == NULL) return NULL;
    K230File *kf = (K230File *)::malloc(sizeof(K230File));
    if (kf == NULL) {
        ::fclose(fp);
        return NULL;
    }
    kf->fp = fp;
    kf->jar = NULL;
    kf->pos = 0;
    kf->writtenJar = writtenJar ? strdup(writtenJar) : NULL;
    return (FileHandle)kf;
}

FileHandle FlintAPI::IO::fopen(const char *fileName, FileMode mode) {
    char fullPath[FILE_NAME_BUFF_SIZE];
    if (!buildFullPath(fileName, fullPath, sizeof(fullPath))) return NULL;

    const char *fmode;
    if (mode & FILE_MODE_CREATE_ALWAYS)
        fmode = (mode & FILE_MODE_READ) ? "w+b" : "wb";
    else if (mode & FILE_MODE_APPEND)
        fmode = (mode & FILE_MODE_READ) ? "a+b" : "ab";
    else if (mode & FILE_MODE_OPEN_ALWAYS)
        fmode = NULL; /* handled below */
    else if (mode & FILE_MODE_CREATE_NEW)
        fmode = (mode & FILE_MODE_READ) ? "w+bx" : "wbx"; /* O_EXCL: fail if it exists */
    else if (mode & FILE_MODE_WRITE)
        fmode = "r+b";
    else
        fmode = "rb";

    if (fmode != NULL && strcmp(fmode, "rb") == 0) {
        bool jar = isJar(fullPath);
        if (jar) {
            K230File *kf = jarOpenCached(fullPath);
            if (kf != NULL) return (FileHandle)kf;
        }
        FILE *fp = ::fopen(fullPath, "rb");
        if (fp != NULL) {
            K230File *kf = loadWhole(fp, fullPath, jar);
            if (kf != NULL) return (FileHandle)kf;
        }
        return wrapFile(fp, NULL);
    }

    /* Any write access makes a cached copy of this file stale.  A read-only
     * open while the write is in progress may cache a partial jar, so the
     * entry is dropped again when the writer closes. */
    jarInvalidate(fullPath);

    FILE *fp;
    if (fmode == NULL) {
        /* Open for read+write, create if not existing */
        fp = ::fopen(fullPath, "r+b");
        if (fp == NULL)
            fp = ::fopen(fullPath, "w+b");
    }
    else
        fp = ::fopen(fullPath, fmode);
    return wrapFile(fp, isJar(fullPath) ? fullPath : NULL);
}

FileResult FlintAPI::IO::fread(FileHandle handle, void *buff, uint32_t btr, uint32_t *br) {
    if (!handle) return FILE_RESULT_ERR;
    K230File *kf = (K230File *)handle;
    if (kf->jar) {
        uint32_t size = kf->jar->size;
        uint32_t avail = (kf->pos < size) ? (size - kf->pos) : 0;
        uint32_t toCopy = (btr < avail) ? btr : avail;
        memcpy(buff, kf->jar->buf + kf->pos, toCopy);
        kf->pos += toCopy;
        *br = toCopy;
        return FILE_RESULT_OK;
    }
    size_t n = ::fread(buff, 1, btr, kf->fp);
    *br = (uint32_t)n;
    if (n < btr && ferror(kf->fp))
        return FILE_RESULT_ERR;
    return FILE_RESULT_OK;
}

FileResult FlintAPI::IO::fwrite(FileHandle handle, void *buff, uint32_t btw, uint32_t *bw) {
    if (!handle) return FILE_RESULT_ERR;
    K230File *kf = (K230File *)handle;
    if (kf->jar) return FILE_RESULT_ERR;
    size_t n = ::fwrite(buff, 1, btw, kf->fp);
    *bw = (uint32_t)n;
    return (n < btw) ? FILE_RESULT_ERR : FILE_RESULT_OK;
}

uint32_t FlintAPI::IO::fsize(FileHandle handle) {
    if (!handle) return 0;
    K230File *kf = (K230File *)handle;
    if (kf->jar) return kf->jar->size;
    struct stat st;
    if (fstat(fileno(kf->fp), &st) == 0 && st.st_size > 0)
        return (uint32_t)st.st_size;
    long cur = ::ftell(kf->fp);
    ::fseek(kf->fp, 0, SEEK_END);
    long s = ::ftell(kf->fp);
    ::fseek(kf->fp, cur, SEEK_SET);
    return (s > 0) ? (uint32_t)s : 0;
}

uint32_t FlintAPI::IO::ftell(FileHandle handle) {
    if (!handle) return 0;
    K230File *kf = (K230File *)handle;
    if (kf->jar) return kf->pos;
    return (uint32_t)::ftell(kf->fp);
}

FileResult FlintAPI::IO::fseek(FileHandle handle, uint32_t offset) {
    if (!handle) return FILE_RESULT_ERR;
    K230File *kf = (K230File *)handle;
    if (kf->jar) {
        kf->pos = (offset <= kf->jar->size) ? offset : kf->jar->size;
        return FILE_RESULT_OK;
    }
    return ::fseek(kf->fp, offset, SEEK_SET) == 0 ? FILE_RESULT_OK : FILE_RESULT_ERR;
}

FileResult FlintAPI::IO::fsync(FileHandle handle) {
    if (!handle) return FILE_RESULT_ERR;
    K230File *kf = (K230File *)handle;
    if (kf->jar) return FILE_RESULT_OK;
    return ::fflush(kf->fp) == 0 ? FILE_RESULT_OK : FILE_RESULT_ERR;
}

FileResult FlintAPI::IO::ftruncate(FileHandle handle, uint32_t length) {
    if (!handle) return FILE_RESULT_ERR;
    K230File *kf = (K230File *)handle;
    if (kf->jar) return FILE_RESULT_ERR;
    ::fflush(kf->fp);
    return ::ftruncate(fileno(kf->fp), length) == 0 ? FILE_RESULT_OK : FILE_RESULT_ERR;
}

FileResult FlintAPI::IO::fclose(FileHandle handle) {
    if (handle == NULL) return FILE_RESULT_OK;
    K230File *kf = (K230File *)handle;
    int ret = 0;
    if (kf->jar) {
        pthread_mutex_lock(&jarCacheMutex);
        jarRelease(kf->jar);
        pthread_mutex_unlock(&jarCacheMutex);
    }
    else {
        ret = ::fclose(kf->fp);
        if (kf->writtenJar != NULL) {
            jarInvalidate(kf->writtenJar);
            ::free(kf->writtenJar);
        }
    }
    ::free(kf);
    return ret == 0 ? FILE_RESULT_OK : FILE_RESULT_ERR;
}

FileResult FlintAPI::IO::fremove(const char *fileName) {
    char fullPath[FILE_NAME_BUFF_SIZE];
    if (!buildFullPath(fileName, fullPath, sizeof(fullPath))) return FILE_RESULT_ERR;
    jarInvalidate(fullPath);
    return ::remove(fullPath) == 0 ? FILE_RESULT_OK : errnoToResult();
}

FileResult FlintAPI::IO::frename(const char *oldName, const char *newName) {
    char oldPath[FILE_NAME_BUFF_SIZE];
    char newPath[FILE_NAME_BUFF_SIZE];
    if (!buildFullPath(oldName, oldPath, sizeof(oldPath)) ||
        !buildFullPath(newName, newPath, sizeof(newPath)))
        return FILE_RESULT_ERR;
    jarInvalidate(oldPath);
    jarInvalidate(newPath);
    return ::rename(oldPath, newPath) == 0 ? FILE_RESULT_OK : errnoToResult();
}

DirHandle FlintAPI::IO::opendir(const char *dirName) {
    char fullPath[FILE_NAME_BUFF_SIZE];
    if (!buildFullPath(dirName, fullPath, sizeof(fullPath))) return NULL;
    return (DirHandle)::opendir(fullPath);
}

FileResult FlintAPI::IO::readdir(DirHandle handle, FileInfo *fileInfo) {
    if (!handle) return FILE_RESULT_ERR;
    struct dirent *entry;
    do {
        entry = ::readdir((DIR *)handle);
    } while (entry != NULL && (strcmp(entry->d_name, ".") == 0 || strcmp(entry->d_name, "..") == 0));

    if (entry == NULL) {
        fileInfo->name[0] = '\0';
        return FILE_RESULT_OK;
    }
    /* Size and time are not filled: a stat() per entry is a FAT lookup that
     * would make directory listings slow on this volume. */
    fillInfo(fileInfo, entry->d_name, NULL);
    if (entry->d_type == DT_DIR)
        fileInfo->directory = 1;
    return FILE_RESULT_OK;
}

FileResult FlintAPI::IO::closedir(DirHandle handle) {
    if (!handle) return FILE_RESULT_OK;
    return ::closedir((DIR *)handle) == 0 ? FILE_RESULT_OK : FILE_RESULT_ERR;
}

FileResult FlintAPI::IO::mkdir(const char *path) {
    char fullPath[FILE_NAME_BUFF_SIZE];
    if (!buildFullPath(path, fullPath, sizeof(fullPath))) return FILE_RESULT_ERR;
    return ::mkdir(fullPath, 0755) == 0 ? FILE_RESULT_OK : errnoToResult();
}
