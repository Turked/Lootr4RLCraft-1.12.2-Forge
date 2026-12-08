package com.mechgaming.lootr4rlcraft.client;

import java.awt.image.BufferedImage;

final class OverlayPixels {
    private OverlayPixels() {
    }

    static BufferedImage compose(BufferedImage base, BufferedImage overlay, int columns, int rows) {
        int width = base.getWidth() * columns;
        int height = base.getHeight() * rows;
        int scale = width / overlay.getWidth();
        if (scale == 0 || width != overlay.getWidth() * scale || height != overlay.getHeight() * scale) {
            return null;
        }

        BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int nativePixel = base.getRGB(x % base.getWidth(), y % base.getHeight());
                int mark = overlay.getRGB(x / scale, y / scale);
                result.setRGB(x, y, over(nativePixel, mark));
            }
        }
        return result;
    }

    static int[] spritePixels(BufferedImage image) {
        int width = image.getWidth();
        int[] pixels = image.getRGB(0, 0, width, image.getHeight(), null, 0, width);
        // Empty atlas texels carry no color into the stitched sprite's mipmaps.
        for (int i = 0; i < pixels.length; i++) {
            if ((pixels[i] >>> 24) == 0) {
                pixels[i] = 0;
            }
        }
        return pixels;
    }

    private static int over(int base, int mark) {
        int alpha = mark >>> 24;
        if (alpha == 0) {
            return base;
        }
        if (alpha == 255) {
            return mark;
        }
        int above = alpha * 255;
        int below = (base >>> 24) * (255 - alpha);
        int total = above + below;
        return ((total + 127) / 255) << 24
                | channel(base, mark, 16, below, above, total) << 16
                | channel(base, mark, 8, below, above, total) << 8
                | channel(base, mark, 0, below, above, total);
    }

    private static int channel(int base, int mark, int shift, int below, int above, int total) {
        return (((base >>> shift) & 255) * below + ((mark >>> shift) & 255) * above + total / 2) / total;
    }
}
