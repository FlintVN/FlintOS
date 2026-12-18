
#ifndef __FLINTOS_HAL_KEY_BOARD_K230_H
#define __FLINTOS_HAL_KEY_BOARD_K230_H

#include "flintos_hal_key_board.h"

class K230KeyBoard : public HAL::KeyBoard {
public:
    void init(void) const;
    HAL::KeyAction read(uint32_t *keyCode) const;
};

#endif /* __FLINTOS_HAL_KEY_BOARD_K230_H */
