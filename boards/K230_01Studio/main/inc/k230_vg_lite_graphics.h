
#ifndef __K230_VG_LITE_GRAPHICS_H
#define __K230_VG_LITE_GRAPHICS_H

#include <stdint.h>

/*
 * Board-internal interface between the VG Lite 2D backend
 * (k230_vg_lite_graphics.cpp) and the display HAL.  The backend implements
 * the flintjvm FlintGfxHooks; frames it returns from present() are scanout
 * slots allocated from one VB pool.
 */

/* VB pool that owns every frame returned by present(). */
uint32_t k230GfxPoolId(void);

/* The display HAL is done choosing what to do with the frame at phys (it was
 * inserted into the VO, or copied by the CPU fallback).  The backend keeps
 * that frame and the one shown before it untouched while the VO may still
 * read them. */
void k230GfxFrameConsumed(uint64_t phys);

#endif /* __K230_VG_LITE_GRAPHICS_H */
