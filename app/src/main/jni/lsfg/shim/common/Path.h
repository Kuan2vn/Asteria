// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once
#include <string>
namespace Path
{
	inline std::string Combine(const std::string& folder, const std::string& name) { return folder + "/" + name; }
} // namespace Path
