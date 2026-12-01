package com.brandon.login2008;

import com.google.inject.Provides;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import javax.inject.Inject;
import net.runelite.api.BufferProvider;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.events.BeforeRender;
import net.runelite.api.events.GameStateChanged;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.WorldService;
import net.runelite.http.api.worlds.WorldResult;
import java.awt.event.MouseEvent;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.util.ImageUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@PluginDescriptor(
	name = "2008 Login Screen",
	description = "2008-style login screen with a world switcher, downloads its art on first run",
	tags = {"login", "2008", "world"}
)
public class Login2008Plugin extends Plugin
{
	private static final Logger log = LoggerFactory.getLogger(Login2008Plugin.class);

	@Inject private Client client;
	@Inject private ClientThread clientThread;
	@Inject private Login2008Config config;
	@Inject private WorldService worldService;
	@Inject private java.util.concurrent.ScheduledExecutorService executor;
	@Inject private okhttp3.OkHttpClient httpClient;
	@Inject private net.runelite.client.config.ConfigManager configManager;

	private WorldScrollWindow scrollWindow;
	private LoginScrollWindow loginWindow;
	// the client's Play Now button, centre point in the login area's coordinates
	private static final java.awt.Point PLAY_NOW = new java.awt.Point(382, 263);
	private java.awt.event.ComponentListener loginOwnerListener;
	/** The login page index the client shows first (the Play Now page); learned on the first login screen. */
	private volatile int homeIndex = -1;
	/** 0 hidden, 1 Play Now page (scroll menu), 2 any other login page (native box, widgets hidden), 3 connecting (scroll status) */
	private volatile int loginMode;
	/** Set when Play now was clicked; connectingIdx is the login page the client then moves to ("Connecting to server"). */
	private volatile boolean playClicked;
	private String lastSig = "";
	private int lobbyFrames;
	private static final int LOBBY_HOLD_FRAMES = 6;
	private volatile int connectingIdx = -1;
	private int retryTick;
	private java.awt.event.ComponentListener ownerListener;

	private BufferedImage source;
	/** Bumped on every start and stop, so a download that finishes after shutDown does not reload art. */
	private final java.util.concurrent.atomic.AtomicInteger session = new java.util.concurrent.atomic.AtomicInteger();
	private LoginBackground background;
	private int lastW, lastH;

	@Provides
	Login2008Config provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(Login2008Config.class);
	}

	@Override
	protected void startUp() throws Exception
	{
		homeIndex = -1;
		loginMode = 0;
		playClicked = false;
		connectingIdx = -1;
		lobbyFrames = 0;
		lastSig = "";
		AssetManager.init(getPluginDirectory());
		final int mySession = session.incrementAndGet();
		executor.execute(() ->
		{
			try
			{
				AssetManager.ensureAssets(httpClient);
			}
			catch (java.io.IOException ex)
			{
				log.warn("2008 Login Screen: could not download assets; the default login screen stays", ex);
				return;
			}
			if (session.get() != mySession)
			{
				return;
			}
			javax.swing.SwingUtilities.invokeLater(ScrollArt::clear);
			clientThread.invoke(this::loadSource);
		});
	}

	@Override
	protected void shutDown()
	{
		session.incrementAndGet();
		background = null;
		source = null;
		javax.swing.SwingUtilities.invokeLater(this::disposeScroll);
		javax.swing.SwingUtilities.invokeLater(this::disposeLogin);
		javax.swing.SwingUtilities.invokeLater(ScrollArt::clear);
		clientThread.invoke(() ->
		{
			client.setLoginScreen(null);
			client.setShouldRenderLoginScreenFire(true);
		});
	}

	private boolean onLoginScreen()
	{
		switch (client.getGameState())
		{
			case STARTING:
			case LOGIN_SCREEN:
			case LOGIN_SCREEN_AUTHENTICATOR:
			case LOGGING_IN:
			case CONNECTION_LOST:
				return true;
			default:
				return false;
		}
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged e)
	{
		if (e.getGameState() == GameState.LOGIN_SCREEN)
		{
			background = null;
		}
		else if (e.getGameState() != GameState.LOGGING_IN && e.getGameState() != GameState.STARTING)
		{
			javax.swing.SwingUtilities.invokeLater(() ->
			{
				if (scrollWindow != null)
				{
					scrollWindow.setVisible(false);
				}
			});
		}
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged e)
	{
		if ("login2008".equals(e.getGroup()))
		{
			clientThread.invoke(this::loadSource);
		}
	}

	private void loadSource()
	{
		if (!AssetManager.isReady())
		{
			return;
		}
		BufferedImage img = AssetManager.image(config.background().resource);
		if (img == null)
		{
			log.warn("2008 Login Screen: could not load the login background");
			return;
		}
		source = img;
		background = null;
	}

	/**
	 * Client thread, before each frame: paint the art over the whole frame buffer. The client then
	 * draws its 765x503 login area, flush to the top and horizontally centred, over it. That area is
	 * our matching crop, so the join is invisible.
	 */
	@Subscribe
	public void onBeforeRender(BeforeRender e)
	{
		if (!onLoginScreen() || source == null)
		{
			// the client keeps drawing its connecting box while it loads the game: keep covering it
			// ... and for a few frames after LOGGED_IN, until the lobby has actually replaced that old frame
			boolean hold = playClicked && (client.getGameState() == GameState.LOADING
				|| client.getGameState() == GameState.LOGGED_IN && ++lobbyFrames < LOBBY_HOLD_FRAMES);
			if (loginMode != 0 && !hold)
			{
				lobbyFrames = 0;
				loginMode = 0;
				playClicked = false;
				connectingIdx = -1;
				javax.swing.SwingUtilities.invokeLater(() -> syncLogin(0));
			}
			return;
		}
		BufferProvider bp = client.getBufferProvider();
		if (bp == null || bp.getPixels() == null)
		{
			return;
		}
		int w = bp.getWidth();
		int h = bp.getHeight();
		int cx = Math.max(0, (w - LoginBackground.CLIENT_W) / 2);
		updateLoginPanel();
		LoginBackground bg = background;
		if (bg == null || !bg.matches(w, h, cx, 0))
		{
			bg = new LoginBackground(source);
			bg.resize(w, h, cx, 0);
			background = bg;
			client.setLoginScreen(ImageUtil.getImageSpritePixels(bg.centre(), client));
			javax.swing.SwingUtilities.invokeLater(() -> { if (loginWindow != null) { loginWindow.repaint(); } });
			client.setShouldRenderLoginScreenFire(!config.hideFire());
			if (w != lastW || h != lastH)
			{
				lastW = w;
				lastH = h;
				log.debug("2008 Login Screen: frame buffer {}x{}, login area at x={}", w, h, cx);
			}
		}
		int[] src = ((DataBufferInt) bg.cover().getRaster().getDataBuffer()).getData();
		int[] dst = bp.getPixels();
		System.arraycopy(src, 0, dst, 0, Math.min(src.length, dst.length));
	}

	/** Client thread, each frame: which login page is the client on? */
	private void updateLoginPanel()
	{
		int mode = 0;
		GameState st = client.getGameState();
		if (st == GameState.LOGIN_SCREEN)
		{
			int idx = client.getLoginIndex();
			if (homeIndex < 0)
			{
				homeIndex = idx;
				log.debug("2008 Login Screen: home login page index {}", idx);
			}
			if (idx == homeIndex)
			{
				if (connectingIdx >= 0)
				{
					playClicked = false;
					connectingIdx = -1;
				}
				mode = 1;
			}
			else
			{
				if (playClicked && connectingIdx < 0)
				{
					connectingIdx = idx;
					log.debug("2008 Login Screen: connecting page index {}", idx);
				}
				mode = playClicked && idx == connectingIdx ? 3 : 2;
			}
		}
		else if (st == GameState.LOGGING_IN)
		{
			playClicked = true;
			mode = 3;
		}
		else if (st != GameState.STARTING && onLoginScreen())
		{
			mode = 2;
		}
		String sig = st + "/" + client.getLoginIndex();
		if (!sig.equals(lastSig))
		{
			lastSig = sig;
			log.debug("2008 Login Screen: state/index {} -> mode {} (playClicked={})", sig, mode, playClicked);
		}
		if (mode != 0 && ++retryTick % 30 == 0 && (loginWindow == null || !loginWindow.isVisible() && mode != 2))
		{
			final int m = mode;
			javax.swing.SwingUtilities.invokeLater(() -> syncLogin(m));
		}
		if (mode != loginMode)
		{
			loginMode = mode;
			final int m = mode;
			javax.swing.SwingUtilities.invokeLater(() -> syncLogin(m));
		}
	}

	private int loginOriginX()
	{
		return Math.max(0, (client.getCanvasWidth() - LoginBackground.CLIENT_W) / 2);
	}

	/** EDT */
	private void syncLogin(int mode)
	{
		if (mode == 0)
		{
			log.debug("2008 Login Screen: syncLogin mode 0 (hide)");
			if (loginWindow != null)
			{
				loginWindow.setVisible(false);
			}
			return;
		}
		java.awt.Canvas canvas = client.getCanvas();
		java.awt.Window owner = canvas == null ? null : javax.swing.SwingUtilities.getWindowAncestor(canvas);
		if (owner == null || !canvas.isShowing())
		{
			log.debug("2008 Login Screen: syncLogin mode {} skipped (owner={} canvasShowing={})", mode, owner != null, canvas.isShowing());
			return;
		}
		if (loginWindow != null && loginWindow.getOwner() != owner)
		{
			disposeLogin();
		}
		if (loginWindow == null)
		{
			loginWindow = new LoginScrollWindow(owner, this::artPatch, () ->
			{
				java.awt.Frame f = owner instanceof java.awt.Frame ? (java.awt.Frame) owner : null;
				String title = f == null ? null : f.getTitle();
				int i = title == null ? -1 : title.indexOf(" - ");
				return i < 0 ? "" : title.substring(i + 3);
			}, client::getWorld, this::playNow, this::showScroll, () -> owner.dispatchEvent(
				new java.awt.event.WindowEvent(owner, java.awt.event.WindowEvent.WINDOW_CLOSING)), this::setVolume);
			loginOwnerListener = new java.awt.event.ComponentAdapter()
			{
				@Override
				public void componentMoved(java.awt.event.ComponentEvent e)
				{
					placeLogin();
				}

				@Override
				public void componentResized(java.awt.event.ComponentEvent e)
				{
					placeLogin();
				}
			};
			owner.addComponentListener(loginOwnerListener);
		}
		clientThread.invoke(() ->
		{
			int v = client.getMusicVolume();
			javax.swing.SwingUtilities.invokeLater(() -> { if (loginWindow != null) { loginWindow.setVolumeStep(Math.round(v / 255f * 4)); } });
		});
		placeLogin();
		loginWindow.setStatus(mode == 3 ? "Connecting to server..." : null);
		loginWindow.setVisible(mode == 1 || mode == 3);
		log.debug("2008 Login Screen: syncLogin mode {} -> visible={} showing={} bounds={}", mode, loginWindow.isVisible(), loginWindow.isShowing(), loginWindow.getBounds());
	}

	/** EDT */
	private void placeLogin()
	{
		java.awt.Canvas canvas = client.getCanvas();
		if (loginWindow == null || canvas == null || !canvas.isShowing())
		{
			return;
		}
		java.awt.Point p = canvas.getLocationOnScreen();
		int ox = Math.max(0, (canvas.getWidth() - LoginBackground.CLIENT_W) / 2);
		java.awt.Point t = new java.awt.Point(p.x + ox + LoginScrollWindow.AREA.x, p.y + LoginScrollWindow.AREA.y);
		if (!t.equals(loginWindow.getLocation()))
		{
			loginWindow.setLocation(t);
		}
	}

	/** EDT: the login art lying under a rectangle of the login area, so native widgets there disappear. */
	private java.awt.image.BufferedImage artPatch(java.awt.Rectangle r)
	{
		LoginBackground bg = background;
		if (bg == null || bg.cover() == null)
		{
			return null;
		}
		java.awt.image.BufferedImage c = bg.cover();
		int x = loginOriginX() + r.x;
		if (x < 0 || x + r.width > c.getWidth() || r.y + r.height > c.getHeight())
		{
			return null;
		}
		return c.getSubimage(x, r.y, r.width, r.height);
	}

	/** EDT: click the client's own Play Now button, so login behaves exactly as before. */
	private void playNow()
	{
		java.awt.Canvas canvas = client.getCanvas();
		if (canvas == null)
		{
			return;
		}
		playClicked = true;
		connectingIdx = -1;
		if (loginWindow != null)
		{
			loginWindow.setStatus("Connecting to server...");
		}
		int x = loginOriginX() + PLAY_NOW.x, y = PLAY_NOW.y;
		long t = System.currentTimeMillis();
		canvas.dispatchEvent(new MouseEvent(canvas, MouseEvent.MOUSE_MOVED, t, 0, x, y, 0, false));
		canvas.dispatchEvent(new MouseEvent(canvas, MouseEvent.MOUSE_PRESSED, t + 40, MouseEvent.BUTTON1_DOWN_MASK, x, y, 1, false, MouseEvent.BUTTON1));
		canvas.dispatchEvent(new MouseEvent(canvas, MouseEvent.MOUSE_RELEASED, t + 90, 0, x, y, 1, false, MouseEvent.BUTTON1));
		canvas.dispatchEvent(new MouseEvent(canvas, MouseEvent.MOUSE_CLICKED, t + 90, 0, x, y, 1, false, MouseEvent.BUTTON1));
	}

	private void setVolume(int step)
	{
		int v = Math.round(step * 255f / 4);
		clientThread.invoke(() ->
		{
			client.setMusicVolume(v);
			net.runelite.api.Preferences pr = client.getPreferences();
			if (pr != null)
			{
				pr.setSoundEffectVolume(v);
				pr.setAreaSoundEffectVolume(v);
			}
		});
	}

	private void disposeLogin()
	{
		if (loginWindow != null)
		{
			if (loginOwnerListener != null && loginWindow.getOwner() != null)
			{
				loginWindow.getOwner().removeComponentListener(loginOwnerListener);
			}
			loginWindow.dispose();
			loginWindow = null;
		}
		loginOwnerListener = null;
	}

	/** EDT */
	private void showScroll()
	{
		java.awt.Canvas canvas = client.getCanvas();
		java.awt.Window owner = canvas == null ? null : javax.swing.SwingUtilities.getWindowAncestor(canvas);
		if (owner == null || !canvas.isShowing())
		{
			return;
		}
		WorldResult result = worldService.getWorlds();
		if (result == null)
		{
			log.warn("2008 Login Screen: world list not available yet");
			return;
		}
		if (scrollWindow != null && scrollWindow.getOwner() != owner)
		{
			disposeScroll();
		}
		if (scrollWindow == null)
		{
			scrollWindow = new WorldScrollWindow(owner, this::hopTo, this::refreshWorlds, this::saveFavourites);
			scrollWindow.setFavourites(loadFavourites());
			ownerListener = new java.awt.event.ComponentAdapter()
			{
				@Override
				public void componentMoved(java.awt.event.ComponentEvent e)
				{
					placeScroll();
				}

				@Override
				public void componentResized(java.awt.event.ComponentEvent e)
				{
					placeScroll();
				}
			};
			owner.addComponentListener(ownerListener);
		}
		scrollWindow.setWorlds(result.getWorlds(), client.getWorld());
		placeScroll();
		scrollWindow.setVisible(true);
		scrollWindow.requestFocus();
	}

	/** EDT: fit the scroll inside the canvas and centre it there, in the owner window's coordinates. */
	private void placeScroll()
	{
		java.awt.Canvas canvas = client.getCanvas();
		if (scrollWindow == null || canvas == null || !canvas.isShowing())
		{
			return;
		}
		scrollWindow.fitTo(canvas.getWidth(), canvas.getHeight());
		java.awt.Point p = canvas.getLocationOnScreen();
		scrollWindow.setLocation(p.x + (canvas.getWidth() - scrollWindow.getWidth()) / 2,
			p.y + (canvas.getHeight() - scrollWindow.getHeight()) / 2);
	}

	private void disposeScroll()
	{
		if (scrollWindow != null)
		{
			if (ownerListener != null && scrollWindow.getOwner() != null)
			{
				scrollWindow.getOwner().removeComponentListener(ownerListener);
			}
			scrollWindow.dispose();
			scrollWindow = null;
		}
		ownerListener = null;
	}

	private java.util.List<Integer> loadFavourites()
	{
		java.util.List<Integer> out = new java.util.ArrayList<>();
		String v = configManager.getConfiguration("login2008", "favourites");
		if (v != null)
		{
			for (String t : v.split(","))
			{
				try
				{
					out.add(Integer.parseInt(t.trim()));
				}
				catch (NumberFormatException ignored)
				{
				}
			}
		}
		return out;
	}

	private void saveFavourites(java.util.Set<Integer> f)
	{
		configManager.setConfiguration("login2008", "favourites",
			f.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(",")));
	}

	/** Called on the EDT: the world list refresh is a network call, so it runs off the UI thread. */
	private void refreshWorlds()
	{
		executor.execute(() ->
		{
			worldService.refresh();
			WorldResult result = worldService.getWorlds();
			int current = client.getWorld();
			javax.swing.SwingUtilities.invokeLater(() ->
			{
				if (result != null && scrollWindow != null)
				{
					scrollWindow.setWorlds(result.getWorlds(), current);
				}
			});
		});
	}

	private void hopTo(int worldId)
	{
		WorldResult result = worldService.getWorlds();
		net.runelite.http.api.worlds.World w = result == null ? null : result.findWorld(worldId);
		if (w == null)
		{
			return;
		}
		clientThread.invoke(() ->
		{
			net.runelite.api.World rs = client.createWorld();
			rs.setActivity(w.getActivity());
			rs.setAddress(w.getAddress());
			rs.setId(w.getId());
			rs.setPlayerCount(w.getPlayers());
			rs.setLocation(w.getRegion() == null ? 0 : w.getRegion().getId());
			int mask = 0;
			for (net.runelite.http.api.worlds.WorldType t : w.getTypes())
			{
				mask |= t.getMask();
			}
			rs.setTypes(net.runelite.api.WorldType.fromMask(mask));
			client.changeWorld(rs);
			log.info("2008 Login Screen: switched to world {}", worldId);
		});
	}
}
