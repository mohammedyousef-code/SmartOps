package com.smartops.userservice.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class RsaKeyProviderTest {

    @TempDir
    Path keysDir;

    @TempDir
    Path exportDir;

    @Test
    void exportCopiesOnlyThePublicKey() throws IOException {
        RsaKeyProvider provider = new RsaKeyProvider(keysDir);

        provider.exportPublicKey(exportDir);

        assertThat(exportDir.resolve("public.pem")).exists();
        assertThat(exportDir.resolve("private.pem")).doesNotExist();
        String exported = Files.readString(exportDir.resolve("public.pem"));
        assertThat(exported).contains("BEGIN PUBLIC KEY").doesNotContain("PRIVATE");
        assertThat(exported).isEqualTo(Files.readString(keysDir.resolve("public.pem")));
    }
}
