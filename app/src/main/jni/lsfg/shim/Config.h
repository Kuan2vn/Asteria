// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once
#include "common/Pcsx2Types.h"
#include <string>
/// The settings core/ reads. Written only by the thread that makes the pictures.
struct LsfgConfig
{
	bool LsfgEnabled = true;
	bool LsfgPerformance = true;
	bool LsfgFp16 = true;
	u8 LsfgFlowScale = 100; ///< 100 = automatic
	u32 LsfgModel = 0; ///< 0 = LSFG 3.1, 1 = LSFG 4, 2 = LSFG 4 until UseLighter()
	u32 LsfgMultiplier = 2;
	u32 LsfgTargetRate = 0;
	std::string LsfgDllPath;
};
extern LsfgConfig GSConfig;
namespace EmuFolders
{
	extern std::string Cache;
}
