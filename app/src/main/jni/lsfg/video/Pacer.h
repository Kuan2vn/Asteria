// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once
#include "common/Pcsx2Types.h"

#include <algorithm>
#include <array>
#include <cmath>

/// Decides how many pictures go between two real ones and on which refresh of the screen each is shown.
///
/// A picture in between needs the real one after it, so real pictures are held back until the ones before them have
/// been shown. The hold is as short as it can be: the way to the screen (`lead`) is learned from the screen's own
/// reports, or reckoned from the system's vsync clock and the GPU's time while there are none, and the pictures are put
/// on whole refreshes. All times are CLOCK_MONOTONIC nanoseconds.
class Pacer
{
public:
	static constexpr u32 MAX_BETWEEN = 4;
	struct Plan
	{
		u32 count = 0; ///< pictures the gap is divided for, 0 = show only the real one
		std::array<bool, MAX_BETWEEN> make{}; ///< the ones that still come in time
		std::array<u64, MAX_BETWEEN> at{}; ///< when to show them, 0 = at once
		u64 real_at = 0;
	};

	void SetRefresh(double ns)
	{
		if (ns > 1e6 && std::abs(ns - m_refresh) > 1e4)
		{
			m_refresh = ns;
			m_grid = 0;
			m_settled = false;
			m_lead = FirstLead();
			Restart();
		}
	}
	/// Pictures a second the source should have, 0 = unknown.
	void SetRate(double hz) { m_nominal = hz > 1 ? 1e9 / hz : 0; }
	/// Real pictures carry the time they are due (a video player) instead of being due at once (a stream).
	void SetDue(bool due) { m_due = due; }
	/// The most pictures between two real ones; fewer when the screen has no room for them.
	void SetBetween(u32 count) { m_wanted = std::min(count, MAX_BETWEEN); }

	/// The system's own clock: a refresh is seen at `seen_ns` and takes the pictures that are ready `latch` before that.
	void SetClock(u64 seen_ns, double latch)
	{
		if (m_refresh <= 0 || latch <= 0)
			return;
		m_latch = latch;
		m_clock = true;
		Align(static_cast<double>(seen_ns), 4);
		if (!m_settled)
			m_lead = Reckoned();
	}

	/// The GPU needed this long for the first picture of a group.
	void SetWork(double ns)
	{
		m_work = std::max(ns, m_work + (ns - m_work) / 64);
		if (m_clock && !m_settled)
			m_lead = Reckoned();
	}

	void Restart()
	{
		m_last = 0;
		m_period = 0;
		m_same = 0;
		m_hold = 0;
		m_shown = 0;
	}

	/// The next real picture is here. `ready` = there is a picture before it to go from.
	Plan Next(u64 now_ns, u64 due_ns, bool ready)
	{
		const double now = static_cast<double>(now_ns);
		const double base = m_due ? static_cast<double>(due_ns) : now;
		const double gap = m_last > 0 ? base - m_last : 0;
		Plan plan;
		if (m_due && !m_wanted)
		{
			// Only passed on, as the player would have shown it itself.
			Restart();
			m_last = m_phase = base;
			m_period = m_nominal;
			plan.real_at = due_ns;
			return plan;
		}
		if (m_last <= 0 || (m_due ? gap < 1e6 : gap < 0) || gap > 150e6 || m_refresh <= 0)
		{
			Restart();
			m_last = m_phase = base;
			m_period = m_nominal;
			if (m_due)
				plan.real_at = due_ns;
			return plan;
		}
		m_last = base;

		// The source's own clock, without the jitter of the way here. Late pictures say less than early ones.
		if (m_period <= 0)
			m_period = gap;
		double steps = std::max(1.0, std::round(gap / m_period));
		// A source that keeps leaving out the same pictures, like a game at 30 in a stream of 60, simply is slower.
		m_same = steps > 1 && steps == m_steps ? m_same + 1 : 0;
		m_steps = steps;
		if (m_same >= 12)
		{
			m_period *= steps;
			m_steps = steps = 1;
			m_same = 0;
		}
		m_period += (gap / steps - m_period) / 32;
		// Pictures that come in bunches look faster than the source can be.
		if (!m_due && m_nominal > 0)
			m_period = std::max(m_period, m_nominal * 0.985);
		const double expected = m_phase + steps * m_period;
		const double off = base - expected;
		if (m_due || std::abs(off) > m_period)
			m_phase = base;
		else
			m_phase = expected + off / (off < 0 ? 6 : 24);
		// How late nine of ten pictures are at most.
		const double behind = m_due ? 0 : std::max(0.0, base - m_phase);
		m_jitter = std::clamp(m_jitter + (behind > m_jitter ? 0.9 : -0.1) * 2e5, 0.0, 20e6);

		// Refreshes from one real picture to the next, and the ones the pictures in between go on.
		const double per_picture = steps * m_period / m_refresh;
		const u32 usual = ready ? Fit(static_cast<int>(std::lround(per_picture))) : 0;
		const double wait = usual ? per_picture - std::max(1.0, std::round(per_picture / (usual + 1))) : 0;
		// Pictures missing before this one: its own way would be longer, but it must not come later for that.
		const double usual_wait = steps > 1.5 ? std::min(wait, m_wait) : (m_wait = wait);

		const double lead = m_lead;
		double hold = lead + m_jitter + usual_wait * m_refresh;
		if (m_due)
		{
			// A player hands pictures over early, so often nothing has to be held back at all.
			hold = std::max(0.0, now + hold - base);
			m_hold = hold > m_hold ? hold : m_hold + (hold - m_hold) / 64;
		}
		else
			m_hold = m_hold > 0 ? m_hold + (hold - m_hold) / 16 : hold;
		const double target = m_phase + m_hold;

		if (!m_due && !usual)
		{
			// Nothing goes in between: no reason to hold a stream's picture back.
			m_shown = 0;
			m_hold = 0;
			return plan;
		}
		if (m_grid <= 0)
		{
			// The screen has not reported yet.
			plan.real_at = ToTime(target);
			plan.count = usual;
			for (u32 i = 0; i < usual; i++)
			{
				plan.make[i] = true;
				plan.at[i] = ToTime(target - per_picture * m_refresh * (usual - i) / (usual + 1));
			}
			m_shown = 0;
			return plan;
		}

		const double soonest = std::ceil((now + lead - SPARE * 0.7 - m_grid) / m_refresh);
		const double exact = (target - m_grid) / m_refresh;
		double real = std::ceil(exact - 0.05);
		// Stay with the rhythm while it is not clearly off, or a source a hair beside the screen's rate would jump
		// to and fro. Too early costs the picture in between its time, too late only a refresh of delay.
		if (m_shown > 0)
		{
			const double rhythm = m_shown + std::max(1.0, std::round(per_picture));
			if (rhythm > exact - 0.2 && rhythm < exact + 1.25)
				real = rhythm;
		}
		real = std::max(real, soonest);
		const double before = m_shown > 0 ? m_shown : real - std::round(per_picture);
		real = std::max(real, before);
		plan.real_at = OnRefresh(real);

		const int room = static_cast<int>(real - before);
		plan.count = ready ? Fit(room) : 0;
		double last = before;
		for (u32 i = 0; i < plan.count; i++)
		{
			double slot = before + std::floor((i + 1.0) * room / (plan.count + 1) + 0.5);
			slot = std::max({slot, soonest, last + 1});
			if (slot >= real)
				continue;
			plan.make[i] = true;
			plan.at[i] = OnRefresh(slot);
			last = slot;
		}
		m_shown = real;
		return plan;
	}

	/// The screen's report of one picture that came at `came_ns`. It could have been shown at `earliest_ns`, and lay
	/// ready for `margin` before the screen took it for that; below 0 when unknown. `first` marks the first picture of
	/// its group, the one that is short of time.
	void Shown(u64 came_ns, u64 wanted_ns, u64 actual_ns, u64 earliest_ns, double margin, bool first)
	{
		if (!actual_ns || m_refresh <= 0)
			return;
		const double actual = static_cast<double>(actual_ns);
		if (!m_clock)
			Align(actual, 16);
		if (!first || !wanted_ns)
			return;
		if (actual - static_cast<double>(wanted_ns) > m_refresh * 1.2)
			m_late++;
		if (margin >= 0)
			m_ways[m_way_count++ % WINDOW] = static_cast<double>(earliest_ns) - static_cast<double>(came_ns) - margin;
		Judge();
	}

	/// The screen never showed this one: the next picture was already there too.
	void Dropped(bool first)
	{
		if (!first)
			return;
		m_late++;
		Judge();
	}

	/// How much later than a picture shown at once a real picture is now shown, in ns.
	double Hold() const { return m_hold; }
	double Lead() const { return m_lead; }
	double Refresh() const { return m_refresh; }
	/// Between two real pictures, in ns.
	double Period() const { return m_period; }

private:
	static constexpr u32 WINDOW = 60;
	static constexpr double SPARE = 1.5e6; ///< kept in hand for an unusually long picture

	/// Moves the grid to a refresh at `seen`, `slowness` times slower than at once.
	void Align(double seen, double slowness)
	{
		if (m_grid <= 0)
		{
			m_grid = seen;
			return;
		}
		const double n = std::round((seen - m_grid) / m_refresh);
		const double off = seen - (m_grid + n * m_refresh);
		// Moved along so the numbers of refreshes stay the same while the origin follows the screen.
		m_grid += off / slowness;
		// The true length of a refresh differs a little from the rounded one the system tells.
		if (n > 200)
			m_refresh += std::clamp(off / n, -50.0, 50.0) / 8;
	}

	/// After enough reports: is `lead` too short or longer than it needs to be?
	void Judge()
	{
		if (++m_seen < (m_settled ? WINDOW : WINDOW / 3))
			return;
		if (m_late > m_seen / 12)
			m_extra += m_settled ? 1e6 : 0;
		else
			m_extra *= 0.8;
		if (const u32 n = std::min(m_way_count, WINDOW); n >= m_seen / 4 && n > 4)
		{
			// The way itself, from the picture's arrival to the screen, without the wait for a refresh.
			auto sorted = m_ways;
			std::nth_element(sorted.begin(), sorted.begin() + n * 11 / 12, sorted.begin() + n);
			m_lead = sorted[n * 11 / 12] + SPARE + m_extra;
		}
		else if (m_late > m_seen / 12)
			m_lead += m_refresh / 3;
		m_lead = std::clamp(m_lead, 2e6, 80e6);
		m_settled = true;
		m_seen = m_late = m_way_count = 0;
	}

	/// Room for this many of the wanted pictures.
	u32 Fit(int refreshes) const { return static_cast<u32>(std::clamp(refreshes - 1, 0, static_cast<int>(m_wanted))); }
	double FirstLead() const { return 2.2 * m_refresh + 4e6; }
	double Reckoned() const { return std::clamp(m_work + m_latch + SPARE + 1e6, 2e6, 80e6); }
	/// The screen takes a picture at the first refresh at or after its time, so half a refresh before is safe.
	u64 OnRefresh(double n) const { return ToTime(m_grid + (n - 0.5) * m_refresh); }
	static u64 ToTime(double t) { return t > 0 ? static_cast<u64>(t) : 0; }

	bool m_due = false;
	u32 m_wanted = 1;
	double m_nominal = 0;
	double m_refresh = 0;
	double m_grid = 0; ///< a moment the screen refreshed; refreshes are counted from it
	double m_last = 0, m_period = 0, m_phase = 0;
	double m_steps = 1; ///< of the source's rhythm since the last picture
	u32 m_same = 0;
	double m_wait = 0, m_hold = 0;
	double m_shown = 0; ///< the refresh the last real picture was put on
	double m_lead = 0;
	double m_jitter = 0, m_extra = 0;
	std::array<double, WINDOW> m_ways{};
	u32 m_way_count = 0, m_seen = 0, m_late = 0;
	bool m_settled = false; ///< the lead is learned from reports
	bool m_clock = false;
	double m_latch = 0, m_work = 5e6;
};
