package com.smartops.ticketservice.storage;

import com.smartops.ticketservice.config.AppProperties;
import com.smartops.ticketservice.exception.NotFoundException;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

@Service
public class LocalStorageService implements StorageService {

    private final Path root;

    public LocalStorageService(AppProperties properties) {
        this.root = Path.of(properties.storage().localDir()).toAbsolutePath().normalize();
    }

    @Override
    public String store(Long ticketId, InputStream content) {
        String key = ticketId + "/" + UUID.randomUUID();
        Path target = resolve(key);
        try {
            Files.createDirectories(target.getParent());
            Files.copy(content, target);
            return key;
        } catch (IOException e) {
            throw new UncheckedIOException("Échec d'écriture du fichier", e);
        }
    }

    @Override
    public Resource load(String storageKey) {
        Path path = resolve(storageKey);
        if (!Files.exists(path)) {
            throw new NotFoundException("Fichier introuvable");
        }
        return new FileSystemResource(path);
    }

    /** Empêche toute sortie du dossier de stockage (path traversal). */
    private Path resolve(String key) {
        Path path = root.resolve(key).normalize();
        if (!path.startsWith(root)) {
            throw new IllegalArgumentException("Chemin de stockage invalide");
        }
        return path;
    }
}
