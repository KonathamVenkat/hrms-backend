package com.hrms.employee.service.impl;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/** Profile photos lose their camera metadata (GPS, device, comments) on upload; the pixels are kept as they are. */
class PhotoMetadataTest {

    private static final byte[] SCAN = {(byte) 0xFF, (byte) 0xDA, 0, 4, 1, 2, 9, 9, 9, (byte) 0xFF, (byte) 0xD9};

    // ── JPEG ─────────────────────────────────────────────────

    @Test
    void jpegLosesExifXmpAndCommentsButKeepsJfifAndThePicture() {
        byte[] jpeg = cat(soi(), app0(), app1Exif(6, "GPS-12.34N"), app1Xmp("<x:xmpmeta>Camera</x:xmpmeta>"),
            segment(0xFE, "secret comment".getBytes(StandardCharsets.US_ASCII)), SCAN);

        byte[] out = PhotoMetadata.strip(jpeg, "image/jpeg");

        assertFalse(contains(out, "GPS-12.34N"));
        assertFalse(contains(out, "Camera"));
        assertFalse(contains(out, "secret comment"));
        assertTrue(contains(out, "JFIF"));
        assertTrue(endsWith(out, SCAN), "everything from the start of the image data is copied unchanged");
    }

    @Test
    void jpegKeepsOnlyTheRotationSoPortraitPhotosStayUpright() {
        byte[] jpeg = cat(soi(), app1Exif(6, "GPS-12.34N"), SCAN);

        byte[] out = PhotoMetadata.strip(jpeg, "image/jpeg");

        assertEquals(6, PhotoMetadata.jpegOrientation(out));
        assertFalse(contains(out, "GPS-12.34N"));
    }

    @Test
    void jpegWithoutRotationGetsNoExifAtAll() {
        byte[] out = PhotoMetadata.strip(cat(soi(), app1Exif(1, "GPS"), SCAN), "image/jpeg");

        assertArrayEquals(cat(soi(), SCAN), out);
    }

    @Test
    void aBrokenJpegIsRefused() {
        byte[] cut = cat(soi(), new byte[]{(byte) 0xFF, (byte) 0xE1, 0x40, 0x00, 'E', 'x'});
        assertThrows(IllegalArgumentException.class, () -> PhotoMetadata.strip(cut, "image/jpeg"));
    }

    // ── PNG ──────────────────────────────────────────────────

    @Test
    void pngLosesTextExifAndTimeChunksButKeepsThePicture() {
        byte[] ihdr = chunk("IHDR", new byte[13]);
        byte[] idat = chunk("IDAT", new byte[]{1, 2, 3});
        byte[] iend = chunk("IEND", new byte[0]);
        byte[] png = cat(pngSignature(), ihdr, chunk("tEXt", "Location\0Juba".getBytes(StandardCharsets.ISO_8859_1)),
            chunk("eXIf", "GPS-12.34N".getBytes(StandardCharsets.US_ASCII)), chunk("tIME", new byte[7]),
            chunk("zTXt", "x".getBytes(StandardCharsets.US_ASCII)), chunk("iTXt", "y".getBytes(StandardCharsets.US_ASCII)),
            idat, iend);

        assertArrayEquals(cat(pngSignature(), ihdr, idat, iend), PhotoMetadata.strip(png, "image/png"));
    }

    @Test
    void aBrokenPngIsRefused() {
        byte[] cut = cat(pngSignature(), new byte[]{0, 0, 0, 13, 'I', 'H', 'D', 'R', 0});
        assertThrows(IllegalArgumentException.class, () -> PhotoMetadata.strip(cut, "image/png"));
    }

    // ── WebP ─────────────────────────────────────────────────

    @Test
    void webpLosesExifAndXmpAndItsHeaderNoLongerAnnouncesThem() {
        byte[] vp8x = new byte[10];
        vp8x[0] = 0x0C;                       // EXIF (0x08) and XMP (0x04) present
        byte[] picture = webpChunk("VP8 ", new byte[]{1, 2, 3});  // odd size: padded
        byte[] webp = riff(cat(webpChunk("VP8X", vp8x), picture,
            webpChunk("EXIF", "GPS-12.34N".getBytes(StandardCharsets.US_ASCII)),
            webpChunk("XMP ", "Camera".getBytes(StandardCharsets.US_ASCII))));

        byte[] out = PhotoMetadata.strip(webp, "image/webp");

        byte[] cleanVp8x = new byte[10];
        assertArrayEquals(riff(cat(webpChunk("VP8X", cleanVp8x), picture)), out);
    }

    @Test
    void aBrokenWebpIsRefused() {
        byte[] cut = cat("RIFF".getBytes(StandardCharsets.US_ASCII), le32(100), "WEBPVP8 ".getBytes(StandardCharsets.US_ASCII), le32(50));
        assertThrows(IllegalArgumentException.class, () -> PhotoMetadata.strip(cut, "image/webp"));
    }

    @Test
    void realJpegAndPngStillOpenAfterStripping() throws Exception {
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(31, 17, java.awt.image.BufferedImage.TYPE_INT_RGB);
        for (String format : new String[]{"jpg", "png"}) {
            ByteArrayOutputStream file = new ByteArrayOutputStream();
            javax.imageio.ImageIO.write(img, format, file);

            byte[] out = PhotoMetadata.strip(file.toByteArray(), format.equals("jpg") ? "image/jpeg" : "image/png");

            java.awt.image.BufferedImage back = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(out));
            assertNotNull(back, format);
            assertEquals(31, back.getWidth(), format);
            assertEquals(17, back.getHeight(), format);
        }
    }

    // ── helpers ──────────────────────────────────────────────

    private static byte[] soi() {
        return new byte[]{(byte) 0xFF, (byte) 0xD8};
    }

    private static byte[] app0() {
        return segment(0xE0, new byte[]{'J', 'F', 'I', 'F', 0, 1, 1, 0, 0, 1, 0, 1, 0, 0});
    }

    /** An EXIF block (big-endian TIFF) with the rotation tag and some text standing in for GPS data. */
    private static byte[] app1Exif(int orientation, String gps) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.writeBytes(new byte[]{'E', 'x', 'i', 'f', 0, 0, 'M', 'M', 0, 42, 0, 0, 0, 8});
        b.writeBytes(new byte[]{0, 1, 0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, (byte) orientation, 0, 0, 0, 0, 0, 0});
        b.writeBytes(gps.getBytes(StandardCharsets.US_ASCII));
        return segment(0xE1, b.toByteArray());
    }

    private static byte[] app1Xmp(String xml) {
        return segment(0xE1, cat("http://ns.adobe.com/xap/1.0/\0".getBytes(StandardCharsets.US_ASCII),
            xml.getBytes(StandardCharsets.US_ASCII)));
    }

    private static byte[] segment(int marker, byte[] payload) {
        int len = payload.length + 2;
        return cat(new byte[]{(byte) 0xFF, (byte) marker, (byte) (len >> 8), (byte) len}, payload);
    }

    private static byte[] pngSignature() {
        return new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
    }

    /** A PNG chunk; the CRC is not checked by the stripper, so zeros stand in for it. */
    private static byte[] chunk(String type, byte[] data) {
        int n = data.length;
        return cat(new byte[]{(byte) (n >> 24), (byte) (n >> 16), (byte) (n >> 8), (byte) n},
            type.getBytes(StandardCharsets.US_ASCII), data, new byte[4]);
    }

    private static byte[] webpChunk(String fourcc, byte[] data) {
        byte[] pad = data.length % 2 == 1 ? new byte[1] : new byte[0];
        return cat(fourcc.getBytes(StandardCharsets.US_ASCII), le32(data.length), data, pad);
    }

    private static byte[] riff(byte[] chunks) {
        return cat("RIFF".getBytes(StandardCharsets.US_ASCII), le32(chunks.length + 4),
            "WEBP".getBytes(StandardCharsets.US_ASCII), chunks);
    }

    private static byte[] le32(int v) {
        return new byte[]{(byte) v, (byte) (v >> 8), (byte) (v >> 16), (byte) (v >> 24)};
    }

    private static byte[] cat(byte[]... parts) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        for (byte[] p : parts) {
            b.writeBytes(p);
        }
        return b.toByteArray();
    }

    private static boolean contains(byte[] haystack, String needle) {
        return new String(haystack, StandardCharsets.ISO_8859_1).contains(needle);
    }

    private static boolean endsWith(byte[] data, byte[] tail) {
        if (data.length < tail.length) {
            return false;
        }
        for (int i = 0; i < tail.length; i++) {
            if (data[data.length - tail.length + i] != tail[i]) {
                return false;
            }
        }
        return true;
    }
}
