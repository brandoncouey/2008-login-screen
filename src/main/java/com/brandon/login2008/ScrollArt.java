package com.brandon.login2008;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import net.runelite.client.util.ImageUtil;

/** parchment scroll, pieced together from the client's own sprites. EDT only. */
final class ScrollArt
{
	private static final Map<String, BufferedImage> img = new HashMap<>();

	/** The HD sprites are authored at 2x; the client draws them at half size. */
	/** EDT: drop the cached sprites (plugin shutdown). */
	static void clear()
	{
		img.clear();
	}

	static BufferedImage half(String name)
	{
		return cached("half_" + name, () ->
		{
			BufferedImage src = sprite(name);
			if (src == null)
			{
				return null;
			}
			int w = Math.max(1, src.getWidth() / 2), h = Math.max(1, src.getHeight() / 2);
			BufferedImage o = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
			for (int y = 0; y < h; y++)
			{
				for (int x = 0; x < w; x++)
				{
					int ar = 0, ag = 0, ab = 0, aa = 0;
					for (int k = 0; k < 4; k++)
					{
						int px = src.getRGB(Math.min(src.getWidth() - 1, x * 2 + (k & 1)), Math.min(src.getHeight() - 1, y * 2 + (k >> 1)));
						int al = px >>> 24;
						aa += al;
						ar += ((px >> 16) & 255) * al;
						ag += ((px >> 8) & 255) * al;
						ab += (px & 255) * al;
					}
					if (aa > 0)
					{
						o.setRGB(x, y, ((aa / 4) << 24) | ((ar / aa) << 16) | ((ag / aa) << 8) | (ab / aa));
					}
				}
			}
			return o;
		});
	}

	/** The roller body strip. Already at half scale: its 31 rows match the cap's tube (rows 6..36 of the 40-row cap). */
	static BufferedImage rollerMid()
	{
		return sprite("scroll_mid");
	}

	static void draw(Graphics2D g, int W, int H)
	{
		draw(g, W, H, 20);
	}

	/** @param inset how far the rollers overhang the parchment on each side */
	static void draw(Graphics2D g, int W, int H, int inset)
	{
		BufferedImage fill = half("scroll_fill"), left = half("scroll_left"), right = half("scroll_right");
		BufferedImage cap = half("scroll_cap"), mid = rollerMid();
		if (fill == null || left == null || right == null || cap == null || mid == null)
		{
			g.setColor(new Color(176, 154, 110));
			g.fillRect(inset + 4, 20, W - 2 * inset - 8, H - 40);
			return;
		}
		int bx = inset, by = 26, bw = W - 2 * inset, bh = H - 52;
		int edge = 48;
		g.setClip(bx, by, bw, bh);
		for (int y = by; y < by + bh; y += fill.getHeight())
		{
			for (int x = bx + edge; x < bx + bw - edge; x += fill.getWidth())
			{
				g.drawImage(fill, x, y, null);
			}
		}
		for (int y = by; y < by + bh; y += left.getHeight())
		{
			g.drawImage(left.getSubimage(0, 0, edge, left.getHeight()), bx, y, null);
			g.drawImage(right.getSubimage(right.getWidth() - edge, 0, edge, right.getHeight()), bx + bw - edge, y, null);
		}
		g.setClip(null);
		for (int ry : new int[] {0, H - 40})
		{
			int gap = W - 2 * cap.getWidth();
			if (gap > 0)
			{
				g.setClip(cap.getWidth(), ry, gap, 40);
				for (int x = cap.getWidth(); x < W - cap.getWidth(); x += mid.getWidth())
				{
					g.drawImage(mid, x, ry + 6, null);
				}
				g.setClip(null);
			}
			g.drawImage(cap, 0, ry, null);
			g.drawImage(cap, W, ry, -cap.getWidth(), cap.getHeight(), null);
		}
	}

	static BufferedImage cached(String key, java.util.function.Supplier<BufferedImage> make)
	{
		if (!img.containsKey(key))
		{
			img.put(key, make.get());
		}
		return img.get(key);
	}

	static BufferedImage sprite(String name)
	{
		return cached(name, () ->
		{
			try
			{
				return ImageUtil.loadImageResource(ScrollArt.class, "ui/" + name + ".png");
			}
			catch (RuntimeException e)
			{
				return null;
			}
		});
	}

}
