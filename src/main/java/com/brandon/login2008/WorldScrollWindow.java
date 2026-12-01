package com.brandon.login2008;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import javax.swing.JPanel;
import javax.swing.JWindow;
import net.runelite.client.ui.FontManager;
import net.runelite.client.util.ImageUtil;
import net.runelite.http.api.worlds.World;
import net.runelite.http.api.worlds.WorldType;

/**
 * "Select a World" scroll shown over the login screen. Icons and parchment are Jagex sprites
 * bundled from the game cache.
 */
final class WorldScrollWindow extends JWindow
{
	private static final int W = 840;
	private static final int H = 700;
	private static final int ROW = 18;
	private static final int ROWS_Y = 140;
	private static final int ROWS0 = ROWS_Y + 22;
	private static final int ROWS_H = H - ROWS0 - 58;
	private static final int ROW_COUNT = ROWS_H / ROW;
	private static final int[] COL_X = {58, 166, 248, 410};
	private static final int ICON_X = 600;
	private static final int TYPE_X = 700;
	private static final Color INK = new Color(60, 40, 20);
	private static final Color TITLE = new Color(112, 40, 16);
	private static final Color BAND = new Color(70, 52, 28);
	private static final Color ROW_A = new Color(84, 66, 38);
	private static final Color ROW_B = new Color(96, 76, 44);
	private static final Color TEXT = new Color(228, 216, 184);
	private static final Color HEAD_TEXT = new Color(255, 214, 120);
	private static final Color HILITE = new Color(255, 255, 255, 40);

	private enum Sort { WORLD, PLAYERS, LOCATION, ACTIVITY, TYPE }

	private JPanel panel;
	private final IntConsumer onPick;
	private final Runnable onRefresh;
	private final java.util.function.Consumer<java.util.Set<Integer>> onFavourites;
	private final java.util.Set<Integer> favourites = new java.util.LinkedHashSet<>();
	private final Font font = FontManager.getRunescapeFont();
	private final Font bold = FontManager.getRunescapeBoldFont();
	private List<World> worlds = new ArrayList<>();
	private Sort sort = Sort.WORLD;
	private boolean descending;
	private int scroll;
	private int hover = -1;
	private int currentWorld;
	private double scale = 1.0;

	WorldScrollWindow(java.awt.Window owner, IntConsumer onPick, Runnable onRefresh,
		java.util.function.Consumer<java.util.Set<Integer>> onFavourites)
	{
		super(owner);
		this.onPick = onPick;
		this.onRefresh = onRefresh;
		this.onFavourites = onFavourites;
		setBackground(new Color(0, 0, 0, 0));
		JPanel p = new JPanel(null)
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				draw((Graphics2D) g);
			}
		};
		p.setOpaque(false);
		p.setPreferredSize(new Dimension(W, H));
		setContentPane(p);
		pack();
		panel = p;
		MouseAdapter m = new MouseAdapter()
		{
			@Override
			public void mouseMoved(MouseEvent e)
			{
				int h = rowAt((int) (e.getX() / scale), (int) (e.getY() / scale));
				if (h != hover)
				{
					hover = h;
					repaint();
				}
			}

			@Override
			public void mousePressed(MouseEvent e)
			{
				click((int) (e.getX() / scale), (int) (e.getY() / scale));
			}

			@Override
			public void mouseWheelMoved(MouseWheelEvent e)
			{
				scroll = clamp(scroll + e.getWheelRotation() * 3);
				repaint();
			}
		};
		p.addMouseListener(m);
		p.addMouseMotionListener(m);
		p.addMouseWheelListener(m);
		p.setFocusable(true);
		p.addKeyListener(new KeyAdapter()
		{
			@Override
			public void keyPressed(KeyEvent e)
			{
				if (e.getKeyCode() == KeyEvent.VK_ESCAPE)
				{
					setVisible(false);
				}
			}
		});
	}

	/** Fit the scroll inside the given area, never larger than its natural size. */
	void fitTo(int availW, int availH)
	{
		double ns = Math.max(0.5, Math.min(1.0, Math.min((availW - 16) / (double) W, (availH - 16) / (double) H)));
		if (Math.abs(ns - scale) < 0.001 && getWidth() > 0)
		{
			return;
		}
		scale = ns;
		panel.setPreferredSize(new Dimension((int) Math.round(W * scale), (int) Math.round(H * scale)));
		pack();
		repaint();
	}

	void setFavourites(java.util.Collection<Integer> f)
	{
		favourites.clear();
		favourites.addAll(f);
	}

	void setWorlds(List<World> all, int current)
	{
		worlds = new ArrayList<>(all);
		currentWorld = current;
		scroll = 0;
		resort();
		repaint();
	}

	private static String country(World w)
	{
		if (w.getRegion() == null)
		{
			return "-";
		}
		switch (w.getRegion().name())
		{
			case "UNITED_STATES_OF_AMERICA": return "United States";
			case "UNITED_KINGDOM": return "United Kingdom";
			case "GERMANY": return "Germany";
			case "AUSTRALIA": return "Australia";
			case "BRAZIL": return "Brazil";
			case "JAPAN": return "Japan";
			case "SINGAPORE": return "Singapore";
			case "SOUTH_AFRICA": return "South Africa";
			default: return w.getRegion().name();
		}
	}

	private static String flagFor(World w)
	{
		if (w.getRegion() == null)
		{
			return null;
		}
		switch (w.getRegion().name())
		{
			case "UNITED_STATES_OF_AMERICA": return "flag_us";
			case "UNITED_KINGDOM": return "flag_gb";
			case "GERMANY": return "flag_de";
			case "AUSTRALIA": return "flag_au";
			default: return null;
		}
	}

	private static boolean members(World w)
	{
		return w.getTypes().contains(WorldType.MEMBERS);
	}

	private void resort()
	{
		Comparator<World> c;
		switch (sort)
		{
			case PLAYERS: c = Comparator.comparingInt(World::getPlayers); break;
			case LOCATION: c = Comparator.comparing(WorldScrollWindow::country); break;
			case ACTIVITY: c = Comparator.comparing(w -> String.valueOf(w.getActivity())); break;
			case TYPE: c = Comparator.comparing(WorldScrollWindow::members); break;
			default: c = Comparator.comparingInt(World::getId);
		}
		Comparator<World> base = descending ? c.reversed().thenComparingInt(World::getId) : c.thenComparingInt(World::getId);
		worlds.sort(Comparator.comparing((World w) -> !favourites.contains(w.getId())).thenComparing(base));
	}

	private int clamp(int s)
	{
		return Math.max(0, Math.min(s, Math.max(0, worlds.size() - ROW_COUNT)));
	}

	private int rowAt(int x, int y)
	{
		if (y < ROWS0 || y >= ROWS0 + ROW_COUNT * ROW || x < 36 || x > W - 52)
		{
			return -1;
		}
		int i = scroll + (y - ROWS0) / ROW;
		return i < worlds.size() ? i : -1;
	}

	private void click(int x, int y)
	{
		if (x >= W - 76 && x <= W - 44 && y >= 54 && y <= 84)
		{
			setVisible(false);
			return;
		}
		if (x >= 44 && x <= 130 && y >= 54 && y <= 80)
		{
			onRefresh.run();
			return;
		}
		if (y >= ROWS_Y - 34 && y < ROWS_Y + 4)
		{
			Sort s = x < COL_X[1] - 6 ? Sort.WORLD : x < COL_X[2] - 6 ? Sort.PLAYERS
				: x < COL_X[3] - 6 ? Sort.LOCATION : x < ICON_X - 6 ? Sort.ACTIVITY : x < TYPE_X - 6 ? Sort.TYPE : Sort.TYPE;
			descending = s == sort && !descending;
			sort = s;
			resort();
			repaint();
			return;
		}
		if (x >= W - 52 && x <= W - 36 && y >= ROWS0 && y < ROWS0 + ROW_COUNT * ROW)
		{
			int track = ROW_COUNT * ROW;
			scroll = clamp(scroll + (y < ROWS0 + 14 ? -1 : y > ROWS0 + track - 14 ? 1 : (y < ROWS0 + track / 2 ? -ROW_COUNT : ROW_COUNT)));
			repaint();
			return;
		}
		int i = rowAt(x, y);
		if (i >= 0 && x < COL_X[0] + 12)
		{
			int id = worlds.get(i).getId();
			if (!favourites.remove(id))
			{
				if (favourites.size() >= 2)
				{
					favourites.remove(favourites.iterator().next());
				}
				favourites.add(id);
			}
			onFavourites.accept(favourites);
			resort();
			repaint();
			return;
		}
		if (i >= 0)
		{
			int id = worlds.get(i).getId();
			setVisible(false);
			onPick.accept(id);
		}
	}

	private void draw(Graphics2D g)
	{
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.scale(scale, scale);
		// parchment body, tiled from the Jagex title-scroll sprite
		ScrollArt.draw(g, W, H);

		g.setColor(TITLE);
		g.setFont(bold.deriveFont(30f));
		String title = "Select a World";
		g.drawString(title, W / 2 - g.getFontMetrics().stringWidth(title) / 2, 78);
		g.setColor(INK);
		g.setFont(font.deriveFont(16f));
		String sub = "Please choose a game world from the list.";
		g.drawString(sub, W / 2 - g.getFontMetrics().stringWidth(sub) / 2, 100);

		BufferedImage refresh = ScrollArt.sprite("refresh");
		if (refresh != null)
		{
			g.drawImage(refresh, 44, 58, null);
		}
		g.drawString("Refresh", 66, 72);
		g.drawString("Current world:", W - 190, 64);
		drawStar(g, currentWorldMembers(), W - 190, 70);
		g.drawString("World " + currentWorld, W - 170, 84);
		BufferedImage close = ScrollArt.sprite("close");
		if (close != null)
		{
			g.drawImage(close, W - 76, 56, null);
		}

		g.setColor(BAND);
		g.fillRect(36, ROWS_Y - 34, W - 72, 38);
		g.setColor(new Color(58, 44, 24));
		g.fillRect(36, ROWS_Y + 4, W - 72, ROWS0 - ROWS_Y - 4);
		g.setFont(bold.deriveFont(16f));
		g.setColor(HEAD_TEXT);
		String[] heads = {"World", "Players", "Location", "Activity", "Type"};
		int[] hx = {COL_X[0] + 28, COL_X[1], COL_X[2], COL_X[3], TYPE_X + 20};
		g.setFont(bold.deriveFont(14f));
		g.setColor(Color.WHITE);
		g.drawString("Click the heart icons to mark your favourite two worlds.", 40, ROWS_Y + 18);
		g.setFont(bold.deriveFont(16f));
		g.setColor(HEAD_TEXT);
		for (int i = 0; i < heads.length; i++)
		{
			g.drawString(heads[i] + (sort.ordinal() == i ? (descending ? " v" : " ^") : ""), hx[i], ROWS_Y - 17);
		}
		BufferedImage su = ScrollArt.sprite("sort_up"), sd = ScrollArt.sprite("sort_down");
		if (su != null && sd != null)
		{
			int[] ax = {hx[0] + 14, hx[1] + 20, hx[2] + 24, hx[3] + 30, hx[4] + 14};
			for (int ai : ax)
			{
				g.drawImage(su, ai - 8, ROWS_Y - 12, null);
				g.drawImage(sd, ai + 6, ROWS_Y - 12, null);
			}
		}
		String[] hi = {"ico_money", "ico_chat", "ico_skull"};
		for (int k = 0; k < 3; k++)
		{
			BufferedImage ic = ScrollArt.sprite(hi[k]);
			if (ic != null)
			{
				g.drawImage(ic, ICON_X + k * 30 + 7 - ic.getWidth() / 2, ROWS_Y - 31, null);
			}
		}
		BufferedImage hp = ScrollArt.sprite("help");
		if (hp != null)
		{
			g.drawImage(hp, ICON_X - 40, ROWS_Y - 32, null);
			g.drawImage(hp, W - 76, ROWS_Y - 32, null);
		}
		{
		}

		g.setFont(font.deriveFont(16f));
		for (int r = 0; r < ROW_COUNT; r++)
		{
			int i = scroll + r;
			if (i >= worlds.size())
			{
				break;
			}
			World w = worlds.get(i);
			int y = ROWS0 + r * ROW;
			g.setColor(r % 2 == 0 ? ROW_A : ROW_B);
			g.fillRect(36, y, W - 72, ROW);
			if (i == hover)
			{
				g.setColor(HILITE);
				g.fillRect(36, y, W - 72, ROW);
			}
			boolean mem = members(w);
			BufferedImage heart = ScrollArt.sprite(favourites.contains(w.getId()) ? "heart_del" : "heart_add");
			if (heart != null)
			{
				g.drawImage(heart, COL_X[0] - 16, y + 3, null);
			}
			drawStar(g, mem, COL_X[0] + 2, y + 1);
			g.setColor(w.getId() == currentWorld ? new Color(255, 120, 100) : TEXT);
			g.drawString("World " + w.getId(), COL_X[0] + 22, y + 14);
			g.setColor(TEXT);
			String pl = w.getPlayers() < 0 ? "-" : Integer.toString(w.getPlayers());
			g.drawString(pl, COL_X[1] + 60 - g.getFontMetrics().stringWidth(pl), y + 14);
			String flag = flagFor(w);
			BufferedImage fi = flag == null ? null : ScrollArt.sprite(flag);
			if (fi != null)
			{
				g.drawImage(fi, COL_X[2], y + 2, null);
			}
			g.drawString(country(w), COL_X[2] + 36, y + 14);
			String act = w.getActivity() == null || w.getActivity().equals("-") ? "-" : w.getActivity();
			g.drawString(clip(g, act, ICON_X - COL_X[3] - 14), COL_X[3], y + 14);
			boolean pvp = w.getTypes().contains(WorldType.PVP) || w.getTypes().contains(WorldType.HIGH_RISK)
				|| w.getTypes().contains(WorldType.DEADMAN);
			for (int k = 0; k < 3; k++)
			{
				drawRule(g, ICON_X + k * 30, y + 1, pvp && k == 2);
			}
			String ti = typeIcon(w);
			BufferedImage tImg = ti == null ? null : ScrollArt.sprite(ti);
			if (tImg != null)
			{
				g.drawImage(tImg, TYPE_X, y + 1, null);
			}
			else
			{
				drawStar(g, mem, TYPE_X, y + 1);
			}
			g.setColor(TEXT);
			g.drawString(mem ? "Members" : "Free", TYPE_X + 20, y + 14);
		}
		int total = worlds.size();
		int sx = W - 52, track = ROW_COUNT * ROW;
		BufferedImage up = ScrollArt.sprite("sb_up"), down = ScrollArt.sprite("sb_down"), mid = ScrollArt.sprite("sb_mid");
		BufferedImage th0 = ScrollArt.sprite("sb_thumb");
		if (up != null && down != null && mid != null)
		{
			for (int y = ROWS0 + 16; y < ROWS0 + track - 16; y += mid.getHeight())
			{
				g.drawImage(mid, sx, y, null);
			}
			g.drawImage(up, sx, ROWS0, null);
			g.drawImage(down, sx, ROWS0 + track - 16, null);
			if (total > ROW_COUNT && th0 != null)
			{
				int area = track - 32;
				int th = Math.max(16, area * ROW_COUNT / total);
				int ty = ROWS0 + 16 + (area - th) * scroll / Math.max(1, total - ROW_COUNT);
				for (int y = ty; y < ty + th; y += th0.getHeight())
				{
					g.drawImage(th0, sx, y, null);
				}
			}
		}
	}

	private BufferedImage dim(BufferedImage src)
	{
		return ScrollArt.cached("dim_heart", () ->
		{
			BufferedImage o = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
			for (int y = 0; y < o.getHeight(); y++)
			{
				for (int x = 0; x < o.getWidth(); x++)
				{
					int a = src.getRGB(x, y);
					int gray = (((a >> 16) & 255) + ((a >> 8) & 255) + (a & 255)) / 3;
					o.setRGB(x, y, ((a >>> 24) / 2 << 24) | (gray << 16) | (gray << 8) | gray);
				}
			}
			return o;
		});
	}

	private static String typeIcon(World w)
	{
		java.util.Set<WorldType> t = w.getTypes();
		if (t.contains(WorldType.DEADMAN)) return "type_deadman";
		if (t.contains(WorldType.PVP)) return "type_pvp";
		if (t.contains(WorldType.HIGH_RISK)) return "type_risk";
		if (t.contains(WorldType.PVP_ARENA)) return "type_arena";
		if (t.contains(WorldType.SEASONAL)) return "type_seasonal";
		if (t.contains(WorldType.QUEST_SPEEDRUNNING)) return "type_speed";
		if (t.contains(WorldType.FRESH_START_WORLD)) return "type_fresh";
		if (t.contains(WorldType.SKILL_TOTAL)) return "type_total";
		if (t.contains(WorldType.BETA_WORLD)) return "beta";
		return null;
	}

	/** Rule marker: grey disc with the red X sprite, or the green check when the rule allows it. */
	private void drawRule(Graphics2D g, int x, int y, boolean allowed)
	{
		if (allowed)
		{
			BufferedImage ck = ScrollArt.sprite("check");
			if (ck != null)
			{
				g.drawImage(ck, x + 7 - ck.getWidth() / 2, y + 7 - ck.getHeight() / 2, null);
			}
			return;
		}
		g.setColor(Color.BLACK);
		g.fillOval(x, y, 15, 15);
		g.setColor(new Color(72, 66, 58));
		g.fillOval(x + 1, y + 1, 13, 13);
		BufferedImage cross = ScrollArt.sprite("no_x");
		if (cross != null)
		{
			g.drawImage(cross, x, y, null);
		}
	}

	private boolean currentWorldMembers()
	{
		for (World w : worlds)
		{
			if (w.getId() == currentWorld)
			{
				return members(w);
			}
		}
		return true;
	}

	private void drawStar(Graphics2D g, boolean members, int x, int y)
	{
		BufferedImage s = ScrollArt.sprite(members ? "star_members" : "star_free");
		if (s != null)
		{
			g.drawImage(s, x, y, null);
		}
	}

	private static String clip(Graphics2D g, String s, int maxW)
	{
		if (g.getFontMetrics().stringWidth(s) <= maxW)
		{
			return s;
		}
		while (s.length() > 1 && g.getFontMetrics().stringWidth(s + "..") > maxW)
		{
			s = s.substring(0, s.length() - 1);
		}
		return s + "..";
	}
}
