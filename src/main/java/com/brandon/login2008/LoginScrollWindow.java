package com.brandon.login2008;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import javax.swing.JPanel;
import javax.swing.JWindow;
import net.runelite.client.ui.FontManager;

/**
 * Replaces the client's native login box with parchment scroll. It sits exactly over that
 * box: first a patch of the same login art (so the box's edges vanish), then the scroll.
 */
final class LoginScrollWindow extends JWindow
{
	/** Size and place of the patch, in the client's 765x503 login area. */
	/** The login area below the OSRS logo (left uncovered so the logo stays): one opaque window, so it moves as a single piece. */
	static final Rectangle AREA = new Rectangle(0, 155, 765, 348);
	/** Where the old 380x330 menu area starts inside AREA. */
	private static final int OX = 192, OY = 34;

	private static final int SW = 290, SH = 280, SX = (380 - SW) / 2;
	private static final Color TITLE = new Color(102, 50, 0);
	private static final Color TITLE_HOT = new Color(150, 84, 10);
	private static final Color SMALL = new Color(16, 13, 9);

	private final Font bold = FontManager.getRunescapeBoldFont().deriveFont(18f);
	private final Font small = FontManager.getRunescapeSmallFont();
	private final java.util.function.Function<Rectangle, BufferedImage> artPatch;
	private BufferedImage lastArt;
	private final Supplier<String> displayName;
	private final IntSupplier world;
	private final Runnable onPlay, onWorld, onQuit;
	private final IntConsumer onVolume;
	private int volumeStep = 4;
	private int hot = -1;
	private String status;

	private final Rectangle playBox = new Rectangle(SX + 60, 62, SW - 120, 40);
	private final Rectangle worldBox = new Rectangle(SX + 60, 102, SW - 120, 34);
	private final Rectangle sliderBox = new Rectangle(SX + (SW - 154) / 2, 180, 154, 28);
	private final Rectangle quitBox = new Rectangle(SX + 100, 206, SW - 200, 26);
	private final Rectangle[] boxes = {playBox, worldBox, quitBox};

	LoginScrollWindow(java.awt.Window owner, java.util.function.Function<Rectangle, BufferedImage> artPatch, Supplier<String> displayName,
		IntSupplier world, Runnable onPlay, Runnable onWorld, Runnable onQuit, IntConsumer onVolume)
	{
		super(owner);
		this.artPatch = artPatch;
		this.displayName = displayName;
		this.world = world;
		this.onPlay = onPlay;
		this.onWorld = onWorld;
		this.onQuit = onQuit;
		this.onVolume = onVolume;
		JPanel p = new JPanel(null)
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				draw((Graphics2D) g);
			}
		};
		p.setPreferredSize(new Dimension(AREA.width, AREA.height));
		setContentPane(p);
		pack();
		MouseAdapter m = new MouseAdapter()
		{
			@Override
			public void mouseMoved(MouseEvent e)
			{
				int h = -1;
				for (int i = 0; i < boxes.length; i++)
				{
					if (boxes[i].contains(pt(e)))
					{
						h = i;
					}
				}
				if (h != hot)
				{
					hot = h;
					repaint();
				}
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				hot = -1;
				repaint();
			}

			@Override
			public void mousePressed(MouseEvent e)
			{
				if (status == null && sliderBox.contains(pt(e)))
				{
					slide(pt(e).x);
				}
			}

			@Override
			public void mouseDragged(MouseEvent e)
			{
				if (sliderBox.contains(pt(e)) || pt(e).y >= sliderBox.y - 40 && pt(e).y <= sliderBox.y + 60)
				{
					slide(pt(e).x);
				}
			}

			@Override
			public void mouseClicked(MouseEvent e)
			{
				if (status != null)
				{
					return;
				}
				if (playBox.contains(pt(e)))
				{
					LoginScrollWindow.this.onPlay.run();
				}
				else if (worldBox.contains(pt(e)))
				{
					LoginScrollWindow.this.onWorld.run();
				}
				else if (quitBox.contains(pt(e)))
				{
					LoginScrollWindow.this.onQuit.run();
				}
			}
		};
		p.addMouseListener(m);
		p.addMouseMotionListener(m);
	}

	/** Non-null: show only this status line instead of the menu (while the client connects). */
	void setStatus(String text)
	{
		status = text;
		repaint();
	}

	void setVolumeStep(int step)
	{
		volumeStep = Math.max(0, Math.min(4, step));
		repaint();
	}

	private static java.awt.Point pt(MouseEvent e)
	{
		return new java.awt.Point(e.getX() - OX, e.getY() - OY);
	}

	private void slide(int x)
	{
		int step = (int) Math.round((x - (sliderBox.x + 33)) / 22.0);
		step = Math.max(0, Math.min(4, step));
		if (step != volumeStep)
		{
			volumeStep = step;
			onVolume.accept(step);
			repaint();
		}
	}

	private void draw(Graphics2D g)
	{
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
		BufferedImage patch = artPatch.apply(AREA);
		if (patch != null)
		{
			lastArt = patch;
		}
		patch = lastArt;
		if (patch != null)
		{
			g.drawImage(patch, 0, 0, null);
		}
		else
		{
			g.setColor(Color.BLACK);
			g.fillRect(0, 0, AREA.width, AREA.height);
		}
		g.translate(OX, OY);
		java.awt.geom.AffineTransform at = g.getTransform();
		g.translate(SX, 0);
		ScrollArt.draw(g, SW, SH, 42);
		g.setTransform(at);

		if (status != null)
		{
			g.setFont(bold);
			g.setColor(new Color(70, 44, 10, 190));
			centred(g, status, SX + SW / 2 + 1, SH / 2 + 7);
			g.setColor(TITLE);
			centred(g, status, SX + SW / 2, SH / 2 + 6);
			return;
		}
		g.setFont(small);
		g.setColor(SMALL);
		centred(g, "Select your display name below to login", SX + SW / 2, 50);
		centred(g, "using your Jagex Account.", SX + SW / 2, 61);

		String name = displayName.get();
		heading(g, name == null || name.isEmpty() ? "Play now" : name, playBox, 0, 20);
		centredSmall(g, name == null || name.isEmpty() ? "(Click to login)" : "(Play now)", playBox, 33);
		heading(g, "World " + world.getAsInt(), worldBox, 1, 12);
		centredSmall(g, "(Click to switch)", worldBox, 25);

		g.setFont(bold);
		g.setColor(TITLE);
		centred(g, "Audio Options", SX + SW / 2, 160);
		g.setFont(small);
		g.setColor(SMALL);
		centred(g, "Master Volume", SX + SW / 2, 174);
		drawSlider(g);

		heading(g, "Quit", quitBox, 2, 18);
	}

	/** login slider: ornate end caps, five ringed bar segments and the red shield knob. */
	private void drawSlider(Graphics2D g)
	{
		BufferedImage cap = ScrollArt.sprite("vol_cap"), bar = ScrollArt.sprite("vol_bar"), knob = ScrollArt.sprite("vol_knob");
		if (cap == null || bar == null || knob == null)
		{
			return;
		}
		int x0 = sliderBox.x, cy = sliderBox.y + sliderBox.height / 2;
		g.drawImage(cap, x0, cy - cap.getHeight() / 2, null);
		for (int i = 0; i < 5; i++)
		{
			g.drawImage(bar, x0 + 22 + i * 22, cy - bar.getHeight() / 2, null);
		}
		g.drawImage(cap, x0 + 154, cy - cap.getHeight() / 2, -cap.getWidth(), cap.getHeight(), null);
		int kx = x0 + 22 + volumeStep * 22 + 11;
		g.drawImage(knob, kx - knob.getWidth() / 2, cy - knob.getHeight() / 2, null);
	}

	private void heading(Graphics2D g, String text, Rectangle box, int index, int baseline)
	{
		g.setFont(bold);
		g.setColor(hot == index ? TITLE_HOT : TITLE);
		centred(g, text, box.x + box.width / 2, box.y + baseline);
	}

	private void centredSmall(Graphics2D g, String text, Rectangle box, int baseline)
	{
		g.setFont(small);
		g.setColor(SMALL);
		centred(g, text, box.x + box.width / 2, box.y + baseline);
	}

	private void centred(Graphics2D g, String text, int cx, int y)
	{
		FontMetrics fm = g.getFontMetrics();
		g.drawString(text, cx - fm.stringWidth(text) / 2, y);
	}
}
