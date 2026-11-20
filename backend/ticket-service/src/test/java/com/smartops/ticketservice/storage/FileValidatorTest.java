package com.smartops.ticketservice.storage;

import com.smartops.ticketservice.exception.BadRequestException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FileValidatorTest {

    private static final long MAX = 10L * 1024 * 1024;
    private static final byte[] PDF_HEAD = "%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] PNG_HEAD = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
    private static final byte[] EXE_HEAD = {'M', 'Z', (byte) 0x90, 0x00, 0x03, 0x00};

    @Test
    void acceptsAValidPdf() {
        FileValidator.Validated v = FileValidator.validate("rapport.pdf", PDF_HEAD, 1000, MAX);

        assertThat(v.safeName()).isEqualTo("rapport.pdf");
        assertThat(v.contentType()).isEqualTo("application/pdf");
    }

    @Test
    void acceptsAValidPngIgnoringExtensionCase() {
        assertThat(FileValidator.validate("Capture.PNG", PNG_HEAD, 500, MAX).contentType()).isEqualTo("image/png");
    }

    @Test
    void rejectsAnExecutableRenamedAsPdf() {
        assertThatThrownBy(() -> FileValidator.validate("facture.pdf", EXE_HEAD, 1000, MAX))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("ne correspond pas");
    }

    @Test
    void rejectsForbiddenExtensions() {
        assertThatThrownBy(() -> FileValidator.validate("virus.exe", EXE_HEAD, 1000, MAX))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> FileValidator.validate("page.html", "<html>".getBytes(StandardCharsets.US_ASCII), 10, MAX))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> FileValidator.validate("sansextension", PDF_HEAD, 10, MAX))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void rejectsEmptyAndOversizedFiles() {
        assertThatThrownBy(() -> FileValidator.validate("a.pdf", PDF_HEAD, 0, MAX)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> FileValidator.validate("a.pdf", PDF_HEAD, MAX + 1, MAX)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void rejectsBinaryContentDisguisedAsText() {
        assertThatThrownBy(() -> FileValidator.validate("notes.txt", EXE_HEAD, 100, MAX))
                .isInstanceOf(BadRequestException.class);
        assertThat(FileValidator.validate("notes.txt", "bonjour".getBytes(StandardCharsets.UTF_8), 7, MAX).contentType())
                .isEqualTo("text/plain");
    }

    @Test
    void sanitizesPathTraversalAndSpecialCharacters() {
        assertThat(FileValidator.sanitize("../../etc/passwd.txt")).isEqualTo("passwd.txt");
        assertThat(FileValidator.sanitize("..\\..\\evil.txt")).isEqualTo("evil.txt");
        assertThat(FileValidator.sanitize("mon rapport (final).pdf")).isEqualTo("mon_rapport__final_.pdf");
    }
}
