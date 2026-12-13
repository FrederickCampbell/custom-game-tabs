package com.freddy.customgametabs;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.SpritePixels;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.SpriteID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.game.SpriteManager;

/** Read-only projection of modern tab stone artwork. All calls occur on the client thread.
 *  No skin plugin is loaded, queried or required. The existing overlay render path owns refresh.
 */
final class TabSkinRenderer
{
    private static final int NORMAL = SpriteID.PreEocStones.MIDDLE;
    private static final int ACTIVE = SpriteID.PreEocStones.MIDDLE_SELECTED;
    private static final int MAX_ART_SIZE = 256;
    private static final Color HOVER_OUTLINE = new Color(255, 255, 255, 120);
    private static final Color ACTIVE_OUTLINE = new Color(255, 224, 143, 220);
    private static final BasicStroke OUTLINE = new BasicStroke(1f);
    private final Client client;
    private final SpriteManager spriteManager;
    // Keys are limited to the two modern row widgets, fourteen stones and two sprite IDs.
    private final Map<Integer, Cached> replacements = new HashMap<>();
    private BufferedImage normalOriginal;
    private BufferedImage activeOriginal;

    TabSkinRenderer(Client client, SpriteManager spriteManager)
    {
        this.client = client;
        this.spriteManager = spriteManager;
    }

    void clear()
    {
        replacements.clear();
        normalOriginal = null;
        activeOriginal = null;
    }

    private static boolean defaultColors(CustomGameTabsConfig c)
    {
        return CustomGameTabsConfig.DEFAULT_BUTTON_COLOR.equals(c.buttonColor())
            && CustomGameTabsConfig.DEFAULT_HOVER_COLOR.equals(c.hoverColor())
            && CustomGameTabsConfig.DEFAULT_SELECTED_COLOR.equals(c.selectedColor())
            && CustomGameTabsConfig.DEFAULT_BORDER_COLOR.equals(c.borderColor());
    }

    /** Return false to leave the original custom fill/border path entirely in control. */
    boolean paint(Graphics2D graphics, CustomGameTabsConfig config, int tabIndex,
        Rectangle2D bounds, boolean selected, boolean hovered, int opacity)
    {
        final SkinAppearance mode = config.skinAppearance();
        if (mode == null || mode == SkinAppearance.CUSTOM
            || (mode == SkinAppearance.AUTO && !defaultColors(config))) return false;
        if (client.getTopLevelInterfaceId() != InterfaceID.TOPLEVEL_PRE_EOC
            || bounds.getWidth() <= 0 || bounds.getHeight() <= 0) return false;

        final Map<Integer, SpritePixels> globals = client.getSpriteOverrides();
        final Map<Integer, SpritePixels> widgets = client.getWidgetSpriteOverrides();
        if (globals == null || widgets == null) return false;
        // The modern background is a repeated stone. Never stretch a whole fixed/classic rail.
        final int rowId = tabIndex >= 0 && tabIndex < 7
            ? InterfaceID.ToplevelPreEoc.SIDE_MOVABLE_BACKGROUND
            : InterfaceID.ToplevelPreEoc.SIDE_STATIC_BACKGROUND;
        final Widget row = client.getWidget(rowId);
        final boolean tileRow = row != null && (row.getSpriteId() == NORMAL || row.getSpriteTiling());
        final SpritePixels rowOverride = tileRow ? widgets.get(rowId) : null;
        final SpritePixels rowGlobal = tileRow && row.getSpriteId() >= 0
            ? globals.get(row.getSpriteId()) : null;
        final SpritePixels normalOverride = globals.get(NORMAL);
        final SpritePixels activeOverride = globals.get(ACTIVE);
        // Widget-specific highlights are only used for the selected tab; never infer selection
        // from the native widget's hidden flag, since CGT hides the original presentation.
        final int stoneId = LayoutSpec.isValidTab(tabIndex) ? LayoutSpec.MODERN.getStoneId(tabIndex) : -1;
        final SpritePixels stoneOverride = stoneId >= 0 ? widgets.get(stoneId) : null;
        if (mode == SkinAppearance.AUTO && rowOverride == null && rowGlobal == null
            && normalOverride == null && activeOverride == null && stoneOverride == null) return false;

        BufferedImage normal = replacement(rowId, rowOverride != null ? rowOverride : rowGlobal);
        if (normal == null) normal = replacement(-NORMAL, normalOverride);
        BufferedImage active = stoneId >= 0 ? replacement(stoneId, stoneOverride) : null;
        if (active == null) active = replacement(-ACTIVE, activeOverride);
        if (mode == SkinAppearance.AUTO && normal == null && active == null) return false;
        final boolean skinnedNormal = normal != null;
        if (normal == null) normal = original(false);
        if (normal == null) return false;

        if (!selected) active = null;
        // A partial pack must not introduce a vanilla red stone over its custom normal
        // tile. If the pack does not supply an active stone, keep its normal art and
        // use a clearly differentiated outline. Native/vanilla mode can use stock art.
        else if (active == null && !skinnedNormal) active = original(true);
        final BufferedImage image = active == null ? normal : active;
        final Graphics2D draw = (Graphics2D) graphics.create();
        try
        {
            draw.clip(bounds);
            draw.setComposite(AlphaComposite.SrcOver.derive(Math.max(0, Math.min(100, opacity)) / 100f));
            draw.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            final AffineTransform transform = AffineTransform.getTranslateInstance(bounds.getX(), bounds.getY());
            transform.scale(bounds.getWidth() / image.getWidth(), bounds.getHeight() / image.getHeight());
            draw.drawImage(image, transform, null);
            if ((selected && (active == null || active == normal)) || (hovered && !selected))
            {
                draw.setStroke(OUTLINE);
                draw.setColor(selected ? ACTIVE_OUTLINE : HOVER_OUTLINE);
                draw.draw(bounds);
            }
        }
        finally { draw.dispose(); }
        return true;
    }

    private BufferedImage replacement(int key, SpritePixels source)
    {
        if (source == null) { replacements.remove(key); return null; }
        Cached cached = replacements.get(key);
        if (cached == null || cached.source != source)
        {
            cached = new Cached(source, padded(source));
            replacements.put(key, cached);
        }
        return cached.image;
    }

    private BufferedImage original(boolean selected)
    {
        BufferedImage image = selected ? activeOriginal : normalOriginal;
        if (image == null)
        {
            image = spriteManager.getSprite(selected ? ACTIVE : NORMAL, 0);
            if (!valid(image)) return null;
            if (selected) activeOriginal = image;
            else normalOriginal = image;
        }
        return image;
    }

    private static boolean valid(BufferedImage image)
    {
        return image != null && validSize(image.getWidth(), image.getHeight());
    }

    private static boolean validSize(int w, int h)
    {
        return w > 0 && h > 0 && w <= MAX_ART_SIZE && h <= MAX_ART_SIZE
            && w <= 2 * h && h <= 2 * w;
    }

    private static BufferedImage padded(SpritePixels source)
    {
        final int w = source.getMaxWidth(), h = source.getMaxHeight();
        final int x = source.getOffsetX(), y = source.getOffsetY();
        final int sw = source.getWidth(), sh = source.getHeight();
        if (!validSize(w, h) || sw <= 0 || sh <= 0 || x < 0 || y < 0
            || (long) x + sw > w || (long) y + sh > h) return null;
        final BufferedImage image = source.toBufferedImage();
        if (image == null || image.getWidth() != sw || image.getHeight() != sh) return null;
        if (x == 0 && y == 0 && sw == w && sh == h) return image;
        final BufferedImage padded = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        final Graphics2D draw = padded.createGraphics();
        try { draw.drawImage(image, x, y, null); }
        finally { draw.dispose(); }
        return padded;
    }

    private static final class Cached
    {
        final SpritePixels source;
        final BufferedImage image;
        Cached(SpritePixels source, BufferedImage image) { this.source = source; this.image = image; }
    }
}
