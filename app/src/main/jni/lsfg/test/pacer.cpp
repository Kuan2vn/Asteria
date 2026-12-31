// SPDX-License-Identifier: GPL-3.0-or-later
// Plays sources with jitter through Pacer onto a make-believe screen and checks rhythm and delay.
#include "Pacer.h"

#include <cstdio>
#include <deque>
#include <random>
#include <vector>

namespace
{
	struct Case
	{
		const char* name;
		double fps, hz;
		u32 between;
		double jitter_ms; ///< mean of the lateness of a picture (exponential)
		double gpu_ms;
		bool due; ///< handed over 50 ms early with its time, as a player does
		double drop; ///< share of pictures the source leaves out
		double min_even, max_delay_ms; ///< what has to come out
		double nominal = 0; ///< what the source claims to be, when that is not `fps`
		double bunch = 0; ///< share of pictures that wait for the next one and come together with it
		double min_rate = 0; ///< images a second that have to come out
	};

	/// With `clock`, the screen reports nothing and only the system's vsync clock is known.
	bool Run(const Case& c, bool clock)
	{
		std::mt19937 random(7);
		std::exponential_distribution<double> late(1.0 / std::max(c.jitter_ms, 1e-6));
		std::uniform_real_distribution<double> uniform(0, 1);
		const double refresh = 1e9 / c.hz * 1.00007, latch = 6e6; // taken 6 ms before it is seen
		const double start = 5e12;
		Pacer pacer;
		pacer.SetRefresh(std::round(1e9 / c.hz));
		pacer.SetRate(c.nominal > 0 ? c.nominal : c.fps);
		pacer.SetDue(c.due);
		pacer.SetBetween(c.between);

		struct Picture
		{
			double ready, wanted, source_time;
			bool first, real;
			double arrived;
		};
		std::deque<Picture> queue;
		std::vector<Picture> shown_pictures;
		std::vector<double> shown_at;
		double last_arrival = 0;
		double n_refresh = 0, gpu_free = 0, last_source = -1, late_plain = 0;
		u32 plain = 0, dropped = 0;
		struct Report
		{
			double at;
			Picture p;
			double actual, margin;
		};
		std::deque<Report> reports;
		const int total = static_cast<int>(c.fps * 40);
		for (int i = 0; i < total; i++)
		{
			if (uniform(random) < c.drop)
				continue;
			const double source = start + i * 1e9 / c.fps;
			double arrive = source + late(random) * 1e6 - (c.due ? 50e6 : 0);
			if (uniform(random) < c.bunch)
				arrive += 1e9 / c.fps;
			arrive = last_arrival = std::max(arrive, last_arrival + 0.2e6);
			// The screen runs up to this moment.
			const auto run = [&](double until) {
				for (;; n_refresh++)
				{
					const double seen = start + n_refresh * refresh, take = seen - latch;
					if (take > until)
						break;
					// Everything that is due replaces what came before it.
					int pick = -1;
					for (size_t q = 0; q < queue.size(); q++)
						if (queue[q].ready <= take && queue[q].wanted <= seen)
							pick = static_cast<int>(q);
						else
							break;
					if (pick < 0)
						continue;
					dropped += pick;
					for (int q = 0; q < pick; q++)
						reports.push_back({seen + 2 * refresh, queue[q], 0, 0});
					const Picture p = queue[pick];
					queue.erase(queue.begin(), queue.begin() + pick + 1);
					shown_pictures.push_back(p);
					shown_at.push_back(seen);
					reports.push_back({seen + 2 * refresh, p, seen, take - p.ready});
				}
			};
			run(arrive);
			while (!reports.empty() && reports.front().at <= arrive)
			{
				const Report r = reports.front();
				reports.pop_front();
				if (clock)
					continue;
				if (r.actual == 0)
					pacer.Dropped(r.p.first);
				else
					pacer.Shown(static_cast<u64>(r.p.arrived), static_cast<u64>(r.p.wanted), static_cast<u64>(r.actual), static_cast<u64>(r.actual), r.margin, r.p.first);
			}
			if (clock && i % 6 == 0)
			{
				pacer.SetClock(static_cast<u64>(start + (n_refresh + 2) * refresh + uniform(random) * 1e5), latch);
				pacer.SetWork(c.gpu_ms * 1e6 * (0.9 + 0.2 * uniform(random)));
			}
			const Pacer::Plan plan = pacer.Next(static_cast<u64>(arrive), static_cast<u64>(source), last_source > 0);
			bool first = true;
			double t = std::max(arrive, gpu_free);
			for (u32 k = 0; k < plan.count; k++)
			{
				if (!plan.make[k])
					continue;
				t += c.gpu_ms * 1e6 * (0.9 + 0.2 * uniform(random)) * (first ? 1.0 : 0.4);
				queue.push_back({t, static_cast<double>(plan.at[k]),
					last_source + (source - last_source) * (k + 1) / (plan.count + 1), first, false, arrive});
				first = false;
			}
			t += 0.5e6;
			gpu_free = t;
			queue.push_back({t, static_cast<double>(plan.real_at), source, first, true, arrive});
			// The same picture without any of this: on the first refresh it can make.
			const double alone = std::ceil((std::max(arrive, c.due ? source - latch : 0) + latch + 0.3e6 - start) / refresh) * refresh + start;
			late_plain += alone - source;
			plain++;
			last_source = source;
		}

		// After ten seconds to settle: steps between pictures seen, and how late real ones are.
		u32 good = 0, steps = 0, real = 0;
		double delay = 0;
		const double from = start + 10e9;
		const double wanted_step = std::max(1.0, std::round(c.hz / c.fps / (std::min<double>(c.between, std::round(c.hz / c.fps) - 1) + 1)));
		for (size_t i = 1; i < shown_at.size(); i++)
		{
			if (shown_at[i] < from)
				continue;
			steps++;
			const double at_screen = (shown_at[i] - shown_at[i - 1]) / refresh;
			good += std::abs(at_screen - wanted_step) < 0.1 && shown_pictures[i].source_time > shown_pictures[i - 1].source_time;
			if (shown_pictures[i].real)
				delay += shown_at[i] - shown_pictures[i].source_time, real++;
		}
		const double even = 100.0 * good / std::max(steps, 1u), ms = delay / std::max(real, 1u) / 1e6, base = late_plain / plain / 1e6;
		const double rate = steps / ((shown_at.back() - from) / 1e9);
		const bool ok = even >= c.min_even && ms - base <= c.max_delay_ms && rate >= c.min_rate;
		std::printf("%-34s %6.1f images/s, even %5.1f%%, dropped %4u, delay %5.1f ms (without %5.1f, added %5.1f), lead %4.1f %s\n",
			c.name, rate, even, dropped, ms, base, ms - base, pacer.Lead() / 1e6, ok ? "ok" : "FAILED");
		return ok;
	}
} // namespace

int main()
{
	const Case cases[] = {
		{"stream 60 on 120, calm", 60, 120, 1, 0.3, 4, false, 0, 98, 18},
		{"stream 60 on 120, usual jitter", 60, 120, 1, 1.0, 4, false, 0, 95, 19},
		{"stream 60 on 120, rough", 60, 120, 1, 3.0, 4, false, 0, 80, 26},
		{"stream 59.94 on 120", 59.94, 120, 1, 0.7, 4, false, 0, 95, 19},
		{"stream 60 on 144", 60, 144, 1, 0.7, 4, false, 0, 0, 19},
		{"stream 60 on 120, slow GPU", 60, 120, 1, 0.7, 9, false, 0, 95, 26},
		{"stream 60 on 120, some missing", 60, 120, 1, 0.7, 4, false, 0.05, 80, 20},
		{"stream 60 on 120, bunches", 60, 120, 1, 0.7, 4, false, 0, 40, 30, 0, 0.15, 90},
		{"stream 60 on 120, many bunches", 60, 120, 1, 1.5, 4, false, 0, 0, 34, 0, 0.4, 75},
		{"stream 60 on 120, game at 30", 30, 120, 1, 0.7, 4, false, 0, 95, 28, 60, 0, 59},
		{"stream 120 on 120, game at 60", 60, 120, 1, 0.7, 4, false, 0, 95, 19, 120},
		{"stream 120 on 144, game at 60", 60, 144, 1, 0.7, 4, false, 0, 0, 19, 120},
		{"stream 60 on 120, game at 45", 60, 120, 1, 0.7, 4, false, 0.25, 0, 26, 0, 0, 80},
		{"stream 30 on 120, x4", 30, 120, 3, 0.7, 4, false, 0, 95, 36},
		{"stream 30 on 60", 30, 60, 1, 0.7, 4, false, 0, 95, 36},
		{"stream 120 on 120, nothing to do", 120, 120, 1, 0.5, 4, false, 0, 90, 1},
		{"video 24 on 120, full", 24, 120, 4, 1.0, 5, true, 0, 97, 9},
		{"video 23.976 on 120, full", 23.976, 120, 4, 1.0, 5, true, 0, 96, 9},
		{"video 30 on 120, x2", 30, 120, 1, 1.0, 5, true, 0, 97, 9},
		{"video 60 on 120", 60, 120, 1, 1.0, 5, true, 0, 97, 9},
		{"video 25 on 120, x4", 25, 120, 3, 1.0, 5, true, 0, 0, 9},
	};
	int failed = 0;
	for (const bool clock : {false, true})
	{
		std::printf(clock ? "\nOnly the system's clock:\n" : "With reports from the screen:\n");
		for (const Case& c : cases)
			failed += !Run(c, clock);
	}
	return failed;
}
