package com.brandon.login2008;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/**
 * One source painting, scaled to cover a container. {@link #centre()} is the crop of that same
 * scaling lying under the game canvas, which is set as the client's login background so the
 * seam between the client-drawn area and the painted surround is invisible.
 */
final class LoginBackground
{
	static final int CLIENT_W = 765;
	static final int CLIENT_H = 503;

	private final BufferedImage source;
	private int w, h, cx, cy;
	private BufferedImage cover;
	private BufferedImage centre;

	LoginBackground(BufferedImage source)
	{
		this.source = source;
	}

	/**
	 * @param w container width, @param h container height
	 * @param cx canvas x inside the container, @param cy canvas y inside the container
	 * @return true when the derived images were rebuilt
	 */
	boolean resize(int w, int h, int cx, int cy)
	{
		if (w <= 0 || h <= 0)
		{
			return false;
		}
		if (cover != null && w == this.w && h == this.h && cx == this.cx && cy == this.cy)
		{
			return false;
		}
		this.w = w;
		this.h = h;
		this.cx = cx;
		this.cy = cy;
		double scale = Math.max(w / (double) source.getWidth(), h / (double) source.getHeight());
		int sw = (int) Math.ceil(source.getWidth() * scale);
		int sh = (int) Math.ceil(source.getHeight() * scale);

		BufferedImage c = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = c.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
		g.drawImage(source, (w - sw) / 2, (h - sh) / 2, sw, sh, null);
		g.dispose();

		BufferedImage mid = new BufferedImage(CLIENT_W, CLIENT_H, BufferedImage.TYPE_INT_RGB);
		Graphics2D m = mid.createGraphics();
		m.drawImage(c, 0, 0, CLIENT_W, CLIENT_H, cx, cy, cx + CLIENT_W, cy + CLIENT_H, null);
		m.dispose();

		cover = c;
		centre = mid;
		return true;
	}

	boolean matches(int w, int h, int cx, int cy)
	{
		return cover != null && w == this.w && h == this.h && cx == this.cx && cy == this.cy;
	}

	BufferedImage cover()
	{
		return cover;
	}

	BufferedImage centre()
	{
		return centre;
	}
}
