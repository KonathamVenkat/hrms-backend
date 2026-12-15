package com.hrms.employee.service.impl;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Set;

/**
 * Removes camera metadata (EXIF with GPS position and device, XMP, comments, text chunks) from an uploaded profile
 * photo by dropping those blocks from the file; the picture data is copied unchanged, so there is no quality loss.
 * A JPEG keeps only its rotation, written back as a minimal EXIF block, so portrait phone photos stay upright.
 * A file whose structure does not hold together is refused ({@link IllegalArgumentException}) rather than stored
 * with its metadata.
 */
final class PhotoMetadata {

    private static final int SOS = 0xDA;
    private static final int EOI = 0xD9;
    private static final int APP0 = 0xE0;
    private static final int APP1 = 0xE1;
    private static final int APP2 = 0xE2;   // ICC colour profile: needed to show the colours right
    private static final int APP14 = 0xEE;  // Adobe colour transform: needed to decode some JPEGs
    private static final int COM = 0xFE;
    private static final int TAG_ORIENTATION = 0x0112;
    private static final byte[] EXIF_ID = {'E', 'x', 'i', 'f', 0, 0};

    private static final Set<String> PNG_METADATA = Set.of("tEXt", "zTXt", "iTXt", "eXIf", "tIME");
    private static final int VP8X_EXIF_AND_XMP_FLAGS = 0x08 | 0x04;

    private PhotoMetadata() {
    }

    /** The photo without its metadata; {@code contentType} is the one detected from the file's signature. */
    static byte[] strip(byte[] bytes, String contentType) {
        return switch (contentType) {
            case "image/jpeg" -> stripJpeg(bytes);
            case "image/png" -> stripPng(bytes);
            case "image/webp" -> stripWebp(bytes);
            default -> throw new IllegalArgumentException("Unsupported image type");
        };
    }

    // ── JPEG: segments up to the start of the image data ────────

    private static byte[] stripJpeg(byte[] in) {
        require(in.length >= 2 && u8(in, 0) == 0xFF && u8(in, 1) == 0xD8);
        ByteArrayOutputStream app0 = new ByteArrayOutputStream();
        ByteArrayOutputStream rest = new ByteArrayOutputStream();
        int orientation = 1;
        int pos = 2;
        while (true) {
            require(pos + 1 < in.length && u8(in, pos) == 0xFF);
            int marker = u8(in, pos + 1);
            if (marker == 0xFF) {             // fill byte before a marker
                pos++;
                continue;
            }
            if (marker == SOS || marker == EOI) {
                rest.write(in, pos, in.length - pos);
                break;
            }
            require(pos + 3 < in.length);
            int end = pos + 2 + u16be(in, pos + 2);
            require(u16be(in, pos + 2) >= 2 && end <= in.length);
            if (marker == APP1 && orientation == 1) {
                orientation = exifOrientation(in, pos + 4, end);
            }
            if (marker == APP0) {
                app0.write(in, pos, end - pos);
            } else if (!isJpegMetadata(marker)) {
                rest.write(in, pos, end - pos);
            }
            pos = end;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(in.length);
        out.write(0xFF);
        out.write(0xD8);
        out.writeBytes(app0.toByteArray());  // JFIF must come first
        if (orientation != 1) {
            out.writeBytes(minimalExif(orientation));
        }
        out.writeBytes(rest.toByteArray());
        return out.toByteArray();
    }

    /** Every APPn block but the colour ones, and comments, carry metadata (EXIF, XMP, IPTC, maker notes). */
    private static boolean isJpegMetadata(int marker) {
        boolean app = marker >= APP0 && marker <= 0xEF;
        return marker == COM || (app && marker != APP0 && marker != APP2 && marker != APP14);
    }

    /** The rotation recorded in a JPEG's EXIF block, 1 (as taken) when there is none. */
    static int jpegOrientation(byte[] jpeg) {
        int pos = 2;
        while (pos + 3 < jpeg.length && u8(jpeg, pos) == 0xFF && u8(jpeg, pos + 1) != SOS) {
            int end = pos + 2 + u16be(jpeg, pos + 2);
            if (u8(jpeg, pos + 1) == APP1 && end <= jpeg.length) {
                int o = exifOrientation(jpeg, pos + 4, end);
                if (o != 1) {
                    return o;
                }
            }
            pos = end;
        }
        return 1;
    }

    /** Reads the orientation tag from IFD0 of an EXIF payload in [from, to); 1 when absent or unreadable. */
    private static int exifOrientation(byte[] b, int from, int to) {
        int tiff = from + EXIF_ID.length;
        if (tiff + 8 > to || !Arrays.equals(b, from, tiff, EXIF_ID, 0, EXIF_ID.length)) {
            return 1;
        }
        boolean big = b[tiff] == 'M';
        long ifd = tiff + u32(b, tiff + 4, big);
        if (ifd + 2 > to) {
            return 1;
        }
        int entries = u16(b, (int) ifd, big);
        for (int i = 0; i < entries; i++) {
            int e = (int) ifd + 2 + i * 12;
            if (e + 12 > to) {
                return 1;
            }
            if (u16(b, e, big) == TAG_ORIENTATION) {
                int value = u16(b, e + 8, big);
                return value >= 2 && value <= 8 ? value : 1;
            }
        }
        return 1;
    }

    /** An APP1 block holding only the orientation tag (big-endian TIFF, one IFD entry). */
    private static byte[] minimalExif(int orientation) {
        return new byte[]{
            (byte) 0xFF, (byte) APP1, 0, 34,
            'E', 'x', 'i', 'f', 0, 0,
            'M', 'M', 0, 42, 0, 0, 0, 8,
            0, 1,
            0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, (byte) orientation, 0, 0,
            0, 0, 0, 0};
    }

    // ── PNG: chunks up to IEND ──────────────────────────────────

    private static byte[] stripPng(byte[] in) {
        require(in.length >= 8);
        ByteArrayOutputStream out = new ByteArrayOutputStream(in.length);
        out.write(in, 0, 8);
        int pos = 8;
        while (true) {
            require(pos + 8 <= in.length);
            long length = u32(in, pos, true);
            require(length <= in.length - pos - 12L);
            int end = pos + 12 + (int) length;
            String type = new String(in, pos + 4, 4, StandardCharsets.US_ASCII);
            if (!PNG_METADATA.contains(type)) {
                out.write(in, pos, end - pos);
            }
            if (type.equals("IEND")) {
                return out.toByteArray();
            }
            pos = end;
        }
    }

    // ── WebP: RIFF chunks ───────────────────────────────────────

    private static byte[] stripWebp(byte[] in) {
        require(in.length >= 12);
        long riffEnd = 8 + u32(in, 4, false);
        require(riffEnd <= in.length);
        ByteArrayOutputStream body = new ByteArrayOutputStream(in.length);
        int pos = 12;
        while (pos < riffEnd) {
            require(pos + 8 <= riffEnd);
            long length = u32(in, pos + 4, false);
            require(length <= riffEnd - pos - 8);
            int end = (int) Math.min(pos + 8 + length + (length & 1), riffEnd);
            String fourcc = new String(in, pos, 4, StandardCharsets.US_ASCII);
            if (fourcc.equals("VP8X") && length >= 1) {
                byte[] chunk = Arrays.copyOfRange(in, pos, end);
                chunk[8] &= (byte) ~VP8X_EXIF_AND_XMP_FLAGS;
                body.writeBytes(chunk);
            } else if (!fourcc.equals("EXIF") && !fourcc.equals("XMP ")) {
                body.write(in, pos, end - pos);
            }
            pos = end;
        }
        int size = body.size() + 4;
        ByteArrayOutputStream out = new ByteArrayOutputStream(size + 8);
        out.writeBytes(new byte[]{'R', 'I', 'F', 'F', (byte) size, (byte) (size >> 8), (byte) (size >> 16),
            (byte) (size >> 24), 'W', 'E', 'B', 'P'});
        out.writeBytes(body.toByteArray());
        return out.toByteArray();
    }

    // ── byte helpers ────────────────────────────────────────────

    private static void require(boolean ok) {
        if (!ok) {
            throw new IllegalArgumentException("The image file is damaged or incomplete.");
        }
    }

    private static int u8(byte[] b, int i) {
        return b[i] & 0xFF;
    }

    private static int u16be(byte[] b, int i) {
        return u16(b, i, true);
    }

    private static int u16(byte[] b, int i, boolean bigEndian) {
        return bigEndian ? (u8(b, i) << 8) | u8(b, i + 1) : (u8(b, i + 1) << 8) | u8(b, i);
    }

    private static long u32(byte[] b, int i, boolean bigEndian) {
        return bigEndian
            ? ((long) u8(b, i) << 24) | (u8(b, i + 1) << 16) | (u8(b, i + 2) << 8) | u8(b, i + 3)
            : ((long) u8(b, i + 3) << 24) | (u8(b, i + 2) << 16) | (u8(b, i + 1) << 8) | u8(b, i);
    }
}
