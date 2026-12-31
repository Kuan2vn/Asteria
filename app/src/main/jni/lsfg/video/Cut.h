// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once
#include "common/Pcsx2Types.h"

#include <algorithm>
#include <array>
#include <cmath>

/// Tells whether a picture starts a new scene, from its colours on a coarse grid. LSFG has no idea of cuts: between
/// two scenes it would melt one into the other.
class Cut
{
public:
	static constexpr u32 COLUMNS = 32, ROWS = 18, CELLS = COLUMNS * ROWS;

	void Reset()
	{
		m_have = m_cut = false;
		m_usual = 0;
	}

	/// `cells` = CELLS colours, 8 bits each of red, green, blue from the lowest bit on.
	bool Next(const u32* cells)
	{
		const std::array<float, CELLS * 3> before = m_last;
		const std::array<float, 3> before_mean = m_mean;
		const float before_spread = m_spread;
		m_mean = {};
		for (u32 i = 0; i < CELLS; i++)
			for (u32 c = 0; c < 3; c++)
				m_mean[c] += (m_last[i * 3 + c] = static_cast<float>(cells[i] >> (c * 8) & 255)) / CELLS;
		m_spread = 0;
		float change = 0;
		for (u32 i = 0; i < CELLS; i++)
			for (u32 c = 0; c < 3; c++)
			{
				// Without the brightness of the whole: a flash or a fade keeps its shapes.
				const float own = m_last[i * 3 + c] - m_mean[c];
				m_spread += std::abs(own) / (CELLS * 3);
				change += std::abs(own - (before[i * 3 + c] - before_mean[c])) / (CELLS * 3);
			}
		if (!m_have)
		{
			m_have = true;
			return false;
		}
		// Two pictures that have nothing to do with each other come to about 1.4, the same scene in motion to far less.
		m_ratio = change / ((m_spread + before_spread) / 2 + 5);
		// A camera swung round fast differs as much in every picture. That is motion, not one cut after the other.
		const bool cut = !m_cut && m_ratio > std::clamp(m_usual * 2.2f, 0.62f, 1.05f);
		m_usual += (m_ratio - m_usual) / (cut || !m_cut ? 8 : 2);
		m_cut = cut;
		return cut;
	}

	/// How much the last picture differed from the one before it.
	float Ratio() const { return m_ratio; }

private:
	std::array<float, CELLS * 3> m_last{};
	std::array<float, 3> m_mean{};
	float m_spread = 0, m_usual = 0, m_ratio = 0;
	bool m_have = false, m_cut = false;
};
