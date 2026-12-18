ROOT_DIR := $(abspath ../..)
FILES_LIB := $(ROOT_DIR)/files/lib
OUT_JAR := $(ROOT_DIR)/files/apps/Settings.jar
BUILD_DIR := build
CLASSES_DIR := $(BUILD_DIR)/classes
SRC_DIR := src

JAVAC := javac
JAR := jar

JFLAGS := -g -Xlint:all,-this-escape -XDstringConcat=inline --release 17 -encoding UTF-8
SEP := $(if $(filter Windows_NT,$(OS)),;,:)
MODULE_PATH := $(FILES_LIB)/java.base.jar$(SEP)$(FILES_LIB)/flint.drawing.jar$(SEP)$(FILES_LIB)/flint.net.jar$(SEP)$(FILES_LIB)/flintos.jar

SRCS := $(shell find $(SRC_DIR) -name '*.java')

.PHONY: all clean

all: $(OUT_JAR)

$(OUT_JAR): $(SRCS) META-INF/MANIFEST.MF $(wildcard res/icons/*)
	@rm -rf $(CLASSES_DIR)
	@mkdir -p $(CLASSES_DIR)
	@echo "[JAVAC] Compiling Settings"
	@"$(JAVAC)" $(JFLAGS) --module-path "$(MODULE_PATH)" --add-modules flintos,flint.drawing,flint.net -d $(CLASSES_DIR) $(SRCS)
	@cp -r res $(CLASSES_DIR)/
	@echo "[JAR] $@"
	@"$(JAR)" --create --file "$@" --manifest META-INF/MANIFEST.MF -0 -C $(CLASSES_DIR) .

clean:
	@rm -rf $(BUILD_DIR)
