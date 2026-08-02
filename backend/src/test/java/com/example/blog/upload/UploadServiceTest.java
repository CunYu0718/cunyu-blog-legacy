package com.example.blog.upload;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.blog.post.EditorDraftRepository;
import com.example.blog.post.PostRepository;
import com.example.blog.post.PostRevisionRepository;
import com.example.blog.post.UploadReference;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.data.domain.Pageable;

class UploadServiceTest {
    @TempDir
    Path uploadRoot;

    @Test
    void coverIsResizedAndReencoded() throws Exception {
        BufferedImage source = new BufferedImage(3000, 30, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = source.createGraphics();
        graphics.setColor(Color.ORANGE);
        graphics.fillRect(0, 0, source.getWidth(), source.getHeight());
        graphics.dispose();
        ByteArrayOutputStream input = new ByteArrayOutputStream();
        ImageIO.write(source, "jpeg", input);

        UploadService service = service();
        UploadResponse response = service.uploadCover(new MockMultipartFile(
                "file", "cover.jpg", "image/jpeg", input.toByteArray()));

        assertThat(response.width()).isEqualTo(2000);
        assertThat(response.height()).isEqualTo(20);
        Path stored = uploadRoot.resolve("covers").resolve(response.filename());
        assertThat(Files.exists(stored)).isTrue();
        BufferedImage optimized = ImageIO.read(stored.toFile());
        assertThat(optimized.getWidth()).isEqualTo(2000);
        assertThat(optimized.getHeight()).isEqualTo(20);
        assertThat(response.size()).isEqualTo(Files.size(stored));
    }

    @Test
    void readsExtendedWebpCanvasDimensions() {
        byte[] webp = new byte[30];
        putAscii(webp, 0, "RIFF");
        putLittleEndian(webp, 4, 22);
        putAscii(webp, 8, "WEBP");
        putAscii(webp, 12, "VP8X");
        putLittleEndian(webp, 16, 10);
        putUnsigned24(webp, 24, 319);
        putUnsigned24(webp, 27, 239);

        assertThat(service().dimensions(webp, "image/webp")).containsExactly(320, 240);
    }

    @Test
    void cleanupReadsOnlyBatchedReferenceProjections() throws Exception {
        PostRepository postRepository = mock(PostRepository.class);
        PostRevisionRepository revisionRepository = mock(PostRevisionRepository.class);
        EditorDraftRepository draftRepository = mock(EditorDraftRepository.class);
        String referencedName = "11111111-1111-1111-1111-111111111111.jpg";
        String orphanName = "22222222-2222-2222-2222-222222222222.jpg";
        Path imageDirectory = Files.createDirectories(uploadRoot.resolve("images"));
        Path referenced = Files.write(imageDirectory.resolve(referencedName), new byte[] {1});
        Path orphan = Files.write(imageDirectory.resolve(orphanName), new byte[] {2});
        FileTime old = FileTime.from(Instant.now().minus(2, ChronoUnit.DAYS));
        Files.setLastModifiedTime(referenced, old);
        Files.setLastModifiedTime(orphan, old);
        when(postRepository.findUploadReferencesAfter(eq(0L), any(Pageable.class))).thenReturn(List.of(
                new UploadReference(7L, null, "/api/uploads/images/" + referencedName)
        ));
        when(revisionRepository.findUploadReferencesAfter(eq(0L), any(Pageable.class))).thenReturn(List.of());
        when(draftRepository.findUploadReferencesAfter(eq(0L), any(Pageable.class))).thenReturn(List.of());
        UploadService service = new UploadService(
                uploadRoot.toString(), 6000, 6000, postRepository, revisionRepository, draftRepository
        );

        service.cleanupUnusedImages();

        assertThat(referenced).exists();
        assertThat(orphan).doesNotExist();
        verify(postRepository).findUploadReferencesAfter(eq(0L), any(Pageable.class));
        verify(revisionRepository).findUploadReferencesAfter(eq(0L), any(Pageable.class));
        verify(draftRepository).findUploadReferencesAfter(eq(0L), any(Pageable.class));
        verify(postRepository, never()).findAll();
        verify(revisionRepository, never()).findAll();
        verify(draftRepository, never()).findAll();
    }

    private UploadService service() {
        return new UploadService(
                uploadRoot.toString(),
                6000,
                6000,
                mock(PostRepository.class),
                mock(PostRevisionRepository.class),
                mock(EditorDraftRepository.class)
        );
    }

    private void putAscii(byte[] target, int offset, String value) {
        for (int index = 0; index < value.length(); index++) {
            target[offset + index] = (byte) value.charAt(index);
        }
    }

    private void putLittleEndian(byte[] target, int offset, int value) {
        target[offset] = (byte) value;
        target[offset + 1] = (byte) (value >>> 8);
        target[offset + 2] = (byte) (value >>> 16);
        target[offset + 3] = (byte) (value >>> 24);
    }

    private void putUnsigned24(byte[] target, int offset, int value) {
        target[offset] = (byte) value;
        target[offset + 1] = (byte) (value >>> 8);
        target[offset + 2] = (byte) (value >>> 16);
    }
}
