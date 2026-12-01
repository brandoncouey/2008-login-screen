package com.brandon.login2008;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.function.Function;
import javax.swing.JPanel;
import javax.swing.JWindow;

/** Paints the login art over a native client widget (a rectangle of the 765x503 login area) to hide it. */
final class ArtPatchWindow extends JWindow
{
	final Rectangle area;

	ArtPatchWindow(java.awt.Window owner, Rectangle area, Function<Rectangle, BufferedImage> art)
	{
		super(owner);
		this.area = area;
		JPanel p = new JPanel(null)
		{
			private BufferedImage last;

			@Override
			protected void paintComponent(Graphics g)
			{
				BufferedImage a = art.apply(area);
				if (a != null)
				{
					last = a;
				}
				if (last != null)
				{
					g.drawImage(last, 0, 0, null);
				}
			}
		};
		p.setPreferredSize(new Dimension(area.width, area.height));
		setContentPane(p);
		pack();
	}
}
