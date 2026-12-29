// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once
/// The log: logcat on Android, stderr on a PC.
struct LsfgConsole
{
#if defined(__GNUC__)
#define LSFG_PRINTF __attribute__((format(printf, 2, 3)))
#else
#define LSFG_PRINTF
#endif
	void WriteLn(const char* format, ...) const LSFG_PRINTF;
	void Warning(const char* format, ...) const LSFG_PRINTF;
	void Error(const char* format, ...) const LSFG_PRINTF;
};
inline constexpr LsfgConsole Console;
