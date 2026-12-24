// SPDX-License-Identifier: MPL-2.0
// CLIPS jumps out only when it is told to exit. Here that stops the module.
#pragma once
typedef int jmp_buf[1];
#define longjmp(where, value) __builtin_trap()
