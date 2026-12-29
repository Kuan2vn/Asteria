// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once
#include <string>
#include <string_view>
namespace fmt
{
	/// Only "{}_{}", the one pattern core/ uses.
	inline std::string format(const char*, std::string_view a, std::string_view b)
	{
		return std::string(a) + "_" + std::string(b);
	}
} // namespace fmt
