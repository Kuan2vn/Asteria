// SPDX-License-Identifier: GPL-3.0-or-later
// Finds the cuts in 32 x 18 rgb24 pictures from a file, such as: ffmpeg -i film -vf scale=32:18:flags=area -pix_fmt rgb24 -f rawvideo out.rgb
#include "Cut.h"

#include <cstdio>
#include <vector>

int main(int argc, char** argv)
{
	std::FILE* const file = argc > 1 ? std::fopen(argv[1], "rb") : nullptr;
	if (!file)
		return 1;
	Cut cut;
	std::vector<u8> raw(Cut::CELLS * 3);
	std::vector<u32> cells(Cut::CELLS);
	for (int n = 0; std::fread(raw.data(), 1, raw.size(), file) == raw.size(); n++)
	{
		for (u32 i = 0; i < Cut::CELLS; i++)
			cells[i] = raw[i * 3] | raw[i * 3 + 1] << 8 | raw[i * 3 + 2] << 16;
		const bool is = cut.Next(cells.data());
		std::printf("%d %.3f %d\n", n, cut.Ratio(), is);
	}
	std::fclose(file);
	return 0;
}
