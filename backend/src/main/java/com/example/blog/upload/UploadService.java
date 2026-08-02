package com.example.blog.upload;

import com.example.blog.common.ApiException;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Iterator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import com.example.blog.post.PostRepository;
import com.example.blog.post.PostRevisionRepository;
import com.example.blog.post.EditorDraftRepository;
import com.example.blog.post.UploadReference;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class UploadService {
    private static final long MAX_BYTES = 5L * 1024L * 1024L;
    private static final int REFERENCE_BATCH_SIZE = 500;
    private static final Set<String> ALLOWED_TYPES = Set.of("image/jpeg", "image/png", "image/webp", "image/gif");

    private final Path uploadRoot;
    private final int maxWidth;
    private final int maxHeight;
    private final PostRepository postRepository;
    private final PostRevisionRepository revisionRepository;
    private final EditorDraftRepository draftRepository;

    public UploadService(
            @Value("${blog.uploads.root:uploads}") String uploadRoot,
            @Value("${blog.uploads.max-width:6000}") int maxWidth,
            @Value("${blog.uploads.max-height:6000}") int maxHeight,
            PostRepository postRepository,
            PostRevisionRepository revisionRepository,
            EditorDraftRepository draftRepository
    ) {
        this.uploadRoot = Paths.get(uploadRoot).toAbsolutePath().normalize();
        this.maxWidth = maxWidth;
        this.maxHeight = maxHeight;
        this.postRepository = postRepository;
        this.revisionRepository = revisionRepository;
        this.draftRepository = draftRepository;
    }

    public UploadResponse uploadCover(MultipartFile file) {
        return uploadImage(file, "covers");
    }

    public UploadResponse uploadContentImage(MultipartFile file) {
        return uploadImage(file, "images");
    }

    private UploadResponse uploadImage(MultipartFile file, String folder) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "请选择图片文件");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "图片不能超过 5MB");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "无法读取图片文件");
        }
        String contentType = detectType(bytes);
        String declaredType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        if (contentType == null || !ALLOWED_TYPES.contains(declaredType) || !contentType.equals(declaredType)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "图片内容与文件类型不匹配");
        }
        int[] dimensions = dimensions(bytes, contentType);
        if (dimensions[0] > maxWidth || dimensions[1] > maxHeight) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "图片尺寸不能超过 " + maxWidth + "×" + maxHeight);
        }
        OptimizedImage optimized = optimize(bytes, contentType, dimensions, folder);

        String extension = extensionFor(contentType);
        String filename = UUID.randomUUID() + extension;
        Path imageDir = uploadRoot.resolve(folder).normalize();
        Path target = imageDir.resolve(filename).normalize();
        if (!target.startsWith(imageDir)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "文件名不合法");
        }

        try {
            Files.createDirectories(imageDir);
            Files.write(target, optimized.bytes());
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "上传失败，请稍后重试");
        }

        return new UploadResponse(
                "/api/uploads/" + folder + "/" + filename,
                filename,
                optimized.bytes().length,
                optimized.width(),
                optimized.height()
        );
    }

    private String extensionFor(String contentType) {
        return switch (contentType.toLowerCase(Locale.ROOT)) {
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            case "image/gif" -> ".gif";
            default -> ".jpg";
        };
    }

    private String detectType(byte[] bytes) {
        if (bytes.length >= 3 && (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8 && (bytes[2] & 0xff) == 0xff) {
            return "image/jpeg";
        }
        if (bytes.length >= 8 && (bytes[0] & 0xff) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G') {
            return "image/png";
        }
        if (bytes.length >= 6 && bytes[0] == 'G' && bytes[1] == 'I' && bytes[2] == 'F') {
            return "image/gif";
        }
        if (bytes.length >= 12 && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return "image/webp";
        }
        return null;
    }

    int[] dimensions(byte[] bytes, String contentType) {
        int[] headerDimensions = switch (contentType) {
            case "image/png" -> pngDimensions(bytes);
            case "image/gif" -> gifDimensions(bytes);
            case "image/jpeg" -> jpegDimensions(bytes);
            case "image/webp" -> webpDimensions(bytes);
            default -> null;
        };
        if (headerDimensions == null || headerDimensions[0] <= 0 || headerDimensions[1] <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "图片文件已损坏");
        }
        if ("image/webp".equals(contentType)) {
            return headerDimensions;
        }
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
            if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "图片文件已损坏");
            }
            if (image.getWidth() != headerDimensions[0] || image.getHeight() != headerDimensions[1]) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "图片尺寸信息不一致");
            }
            return headerDimensions;
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "图片文件已损坏");
        }
    }

    private OptimizedImage optimize(byte[] bytes, String contentType, int[] dimensions, String folder) {
        if ("image/gif".equals(contentType) || "image/webp".equals(contentType)) {
            return new OptimizedImage(bytes, dimensions[0], dimensions[1]);
        }
        int preferredMaximum = "covers".equals(folder) ? 2000 : 2400;
        int targetMaxWidth = Math.min(maxWidth, preferredMaximum);
        int targetMaxHeight = Math.min(maxHeight, preferredMaximum);
        double scale = Math.min(1.0, Math.min(
                (double) targetMaxWidth / dimensions[0],
                (double) targetMaxHeight / dimensions[1]
        ));
        int width = Math.max(1, (int) Math.round(dimensions[0] * scale));
        int height = Math.max(1, (int) Math.round(dimensions[1] * scale));
        try {
            BufferedImage source = ImageIO.read(new ByteArrayInputStream(bytes));
            if (source == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "图片文件已损坏");
            }
            int imageType = "image/jpeg".equals(contentType) ? BufferedImage.TYPE_INT_RGB : BufferedImage.TYPE_INT_ARGB;
            BufferedImage output = new BufferedImage(width, height, imageType);
            Graphics2D graphics = output.createGraphics();
            try {
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                graphics.drawImage(source, 0, 0, width, height, null);
            } finally {
                graphics.dispose();
            }
            byte[] encoded = "image/jpeg".equals(contentType) ? encodeJpeg(output) : encodePng(output);
            return new OptimizedImage(encoded, width, height);
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "图片文件已损坏");
        }
    }

    private byte[] encodeJpeg(BufferedImage image) throws IOException {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) {
            throw new IOException("JPEG writer unavailable");
        }
        ImageWriter writer = writers.next();
        try (ByteArrayOutputStream output = new ByteArrayOutputStream();
             ImageOutputStream imageOutput = ImageIO.createImageOutputStream(output)) {
            writer.setOutput(imageOutput);
            ImageWriteParam params = writer.getDefaultWriteParam();
            if (params.canWriteCompressed()) {
                params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                params.setCompressionQuality(0.85f);
            }
            writer.write(null, new IIOImage(image, null, null), params);
            imageOutput.flush();
            return output.toByteArray();
        } finally {
            writer.dispose();
        }
    }

    private byte[] encodePng(BufferedImage image) throws IOException {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            if (!ImageIO.write(image, "png", output)) {
                throw new IOException("PNG writer unavailable");
            }
            return output.toByteArray();
        }
    }

    private int[] pngDimensions(byte[] bytes) {
        if (bytes.length < 24 || bytes[12] != 'I' || bytes[13] != 'H' || bytes[14] != 'D' || bytes[15] != 'R') {
            return null;
        }
        return new int[] {readIntBigEndian(bytes, 16), readIntBigEndian(bytes, 20)};
    }

    private int[] gifDimensions(byte[] bytes) {
        if (bytes.length < 10) {
            return null;
        }
        return new int[] {readUnsignedShortLittleEndian(bytes, 6), readUnsignedShortLittleEndian(bytes, 8)};
    }

    private int[] jpegDimensions(byte[] bytes) {
        int offset = 2;
        while (offset + 3 < bytes.length) {
            while (offset < bytes.length && (bytes[offset] & 0xff) != 0xff) {
                offset++;
            }
            while (offset < bytes.length && (bytes[offset] & 0xff) == 0xff) {
                offset++;
            }
            if (offset >= bytes.length) {
                return null;
            }
            int marker = bytes[offset++] & 0xff;
            if (marker == 0xd8 || marker == 0x01 || (marker >= 0xd0 && marker <= 0xd7)) {
                continue;
            }
            if (marker == 0xd9 || marker == 0xda || offset + 1 >= bytes.length) {
                return null;
            }
            int length = readUnsignedShortBigEndian(bytes, offset);
            if (length < 2 || offset + length > bytes.length) {
                return null;
            }
            if (isStartOfFrame(marker)) {
                if (length < 7) {
                    return null;
                }
                return new int[] {
                        readUnsignedShortBigEndian(bytes, offset + 5),
                        readUnsignedShortBigEndian(bytes, offset + 3)
                };
            }
            offset += length;
        }
        return null;
    }

    private boolean isStartOfFrame(int marker) {
        return marker >= 0xc0 && marker <= 0xcf && marker != 0xc4 && marker != 0xc8 && marker != 0xcc;
    }

    private int[] webpDimensions(byte[] bytes) {
        if (bytes.length < 30 || Integer.toUnsignedLong(readIntLittleEndian(bytes, 4)) + 8L > bytes.length) {
            return null;
        }
        int offset = 12;
        while (offset + 8 <= bytes.length) {
            String chunk = new String(bytes, offset, 4, java.nio.charset.StandardCharsets.US_ASCII);
            long chunkSize = Integer.toUnsignedLong(readIntLittleEndian(bytes, offset + 4));
            long payloadEnd = (long) offset + 8L + chunkSize;
            if (payloadEnd > bytes.length) {
                return null;
            }
            int payload = offset + 8;
            if ("VP8X".equals(chunk) && chunkSize >= 10) {
                return new int[] {1 + readUnsigned24LittleEndian(bytes, payload + 4), 1 + readUnsigned24LittleEndian(bytes, payload + 7)};
            }
            if ("VP8L".equals(chunk) && chunkSize >= 5 && (bytes[payload] & 0xff) == 0x2f) {
                int b1 = bytes[payload + 1] & 0xff;
                int b2 = bytes[payload + 2] & 0xff;
                int b3 = bytes[payload + 3] & 0xff;
                int b4 = bytes[payload + 4] & 0xff;
                return new int[] {1 + b1 + ((b2 & 0x3f) << 8), 1 + (b2 >>> 6) + (b3 << 2) + ((b4 & 0x0f) << 10)};
            }
            if ("VP8 ".equals(chunk) && chunkSize >= 10
                    && (bytes[payload + 3] & 0xff) == 0x9d
                    && (bytes[payload + 4] & 0xff) == 0x01
                    && (bytes[payload + 5] & 0xff) == 0x2a) {
                return new int[] {
                        readUnsignedShortLittleEndian(bytes, payload + 6) & 0x3fff,
                        readUnsignedShortLittleEndian(bytes, payload + 8) & 0x3fff
                };
            }
            long next = payloadEnd + (chunkSize & 1L);
            if (next > Integer.MAX_VALUE) {
                return null;
            }
            offset = (int) next;
        }
        return null;
    }

    private int readIntBigEndian(byte[] bytes, int offset) {
        return ((bytes[offset] & 0xff) << 24) | ((bytes[offset + 1] & 0xff) << 16)
                | ((bytes[offset + 2] & 0xff) << 8) | (bytes[offset + 3] & 0xff);
    }

    private int readIntLittleEndian(byte[] bytes, int offset) {
        return (bytes[offset] & 0xff) | ((bytes[offset + 1] & 0xff) << 8)
                | ((bytes[offset + 2] & 0xff) << 16) | ((bytes[offset + 3] & 0xff) << 24);
    }

    private int readUnsignedShortBigEndian(byte[] bytes, int offset) {
        return ((bytes[offset] & 0xff) << 8) | (bytes[offset + 1] & 0xff);
    }

    private int readUnsignedShortLittleEndian(byte[] bytes, int offset) {
        return (bytes[offset] & 0xff) | ((bytes[offset + 1] & 0xff) << 8);
    }

    private int readUnsigned24LittleEndian(byte[] bytes, int offset) {
        return (bytes[offset] & 0xff) | ((bytes[offset + 1] & 0xff) << 8) | ((bytes[offset + 2] & 0xff) << 16);
    }

    private record OptimizedImage(byte[] bytes, int width, int height) {
    }

    @org.springframework.scheduling.annotation.Scheduled(cron = "${blog.uploads.cleanup-cron:0 40 3 * * *}")
    public void cleanupUnusedImages() {
        if (!Files.isDirectory(uploadRoot)) {
            return;
        }
        Set<String> references = new HashSet<>();
        collectReferences(references, postRepository::findUploadReferencesAfter);
        collectReferences(references, revisionRepository::findUploadReferencesAfter);
        collectReferences(references, draftRepository::findUploadReferencesAfter);
        FileTime cutoff = FileTime.from(Instant.now().minus(24, ChronoUnit.HOURS));
        try (var paths = Files.walk(uploadRoot)) {
            paths.filter(Files::isRegularFile).forEach(path -> {
                String relative = uploadRoot.relativize(path).toString().replace('\\', '/');
                String url = "/api/uploads/" + relative;
                try {
                    if (!references.contains(url) && Files.getLastModifiedTime(path).compareTo(cutoff) < 0) {
                        Files.deleteIfExists(path);
                    }
                } catch (IOException ignored) {
                    // A later cleanup pass can retry files that are temporarily unavailable.
                }
            });
        } catch (IOException ignored) {
            // Upload cleanup must not interrupt the application.
        }
    }

    private void collectReferences(
            Set<String> references,
            BiFunction<Long, Pageable, List<UploadReference>> pageLoader
    ) {
        long afterId = 0;
        Pageable limit = PageRequest.of(0, REFERENCE_BATCH_SIZE);
        while (true) {
            List<UploadReference> batch = pageLoader.apply(afterId, limit);
            if (batch.isEmpty()) {
                return;
            }
            batch.forEach(reference -> {
                collectReferences(references, reference.coverImageUrl());
                collectReferences(references, reference.content());
            });
            if (batch.size() < REFERENCE_BATCH_SIZE) {
                return;
            }
            afterId = batch.get(batch.size() - 1).id();
        }
    }

    private void collectReferences(Set<String> references, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("/api/uploads/(?:covers|images)/[a-f0-9-]+\\.(?:jpg|png|webp|gif)", java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(value);
        while (matcher.find()) {
            references.add(matcher.group());
        }
    }
}
