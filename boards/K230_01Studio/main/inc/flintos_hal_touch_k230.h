
#ifndef __FLINTOS_HAL_TOUCH_K230_H
#define __FLINTOS_HAL_TOUCH_K230_H

#include "flintos_hal_touch.h"

class K230Touch : public HAL::Touch {
public:
    void init(void) const;
    bool read(uint16_t *x, uint16_t *y) const;
};

#endif /* __FLINTOS_HAL_TOUCH_K230_H */
