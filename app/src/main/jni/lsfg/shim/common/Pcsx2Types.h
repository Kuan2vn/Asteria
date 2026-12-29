// SPDX-License-Identifier: GPL-3.0-or-later
// What the LSFG passes in core/ take from the emulator they were ported to, cut down to what they use.
// core/ stays a verbatim copy, so a newer version of it can be dropped in.
#pragma once
#include <cstdint>
using u8 = std::uint8_t;
using u16 = std::uint16_t;
using u32 = std::uint32_t;
using u64 = std::uint64_t;
using s8 = std::int8_t;
using s16 = std::int16_t;
using s32 = std::int32_t;
using s64 = std::int64_t;
#define __forceinline_odr inline
#ifndef _MSC_VER
#define __fi inline
#endif
