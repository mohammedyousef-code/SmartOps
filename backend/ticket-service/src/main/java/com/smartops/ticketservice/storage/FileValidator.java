package com.smartops.ticketservice.storage;

import com.smartops.ticketservice.exception.BadRequestException;

import java.util.Locale;
import java.util.Map;

/**
 * Validation des fichiers déposés : taille, extension autorisée, signature binaire (« magic bytes »)
 * cohérente avec l'extension, nom nettoyé. Le type MIME envoyé par le client n'est jamais utilisé.
 */
public final class FileValidator {

    private static final Map<String, String> MIME_BY_EXTENSION = Map.of(
            "png", "image/png",
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "gif", "image/gif",
            "pdf", "application/pdf",
            "txt", "text/plain",
            "log", "text/plain");

    public record Validated(String safeName, String contentType) {
    }

    private FileValidator() {
    }

    public static Validated validate(String originalName, byte[] head, long size, long maxSize) {
        if (size <= 0) {
            throw new BadRequestException("Le fichier est vide");
        }
        if (size > maxSize) {
            throw new BadRequestException("Le fichier dépasse la taille maximale de " + (maxSize / (1024 * 1024)) + " Mo");
        }
        if (originalName == null || originalName.isBlank()) {
            throw new BadRequestException("Nom de fichier manquant");
        }

        String safeName = sanitize(originalName);
        int dot = safeName.lastIndexOf('.');
        String extension = dot < 0 ? "" : safeName.substring(dot + 1).toLowerCase(Locale.ROOT);
        String contentType = MIME_BY_EXTENSION.get(extension);
        if (contentType == null) {
            throw new BadRequestException("Type de fichier non autorisé (autorisés : png, jpg, gif, pdf, txt, log)");
        }
        if (!signatureMatches(extension, head)) {
            throw new BadRequestException("Le contenu du fichier ne correspond pas à son extension");
        }
        return new Validated(safeName, contentType);
    }

    static String sanitize(String name) {
        String base = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1);
        String cleaned = base.replaceAll("[^A-Za-z0-9._-]", "_");
        if (cleaned.length() > 100) {
            int dot = cleaned.lastIndexOf('.');
            String ext = dot >= 0 ? cleaned.substring(dot) : "";
            cleaned = cleaned.substring(0, 100 - ext.length()) + ext;
        }
        return cleaned;
    }

    private static boolean signatureMatches(String extension, byte[] head) {
        return switch (extension) {
            case "png" -> startsWith(head, 0x89, 0x50, 0x4E, 0x47);
            case "jpg", "jpeg" -> startsWith(head, 0xFF, 0xD8, 0xFF);
            case "gif" -> startsWith(head, 0x47, 0x49, 0x46, 0x38);
            case "pdf" -> startsWith(head, 0x25, 0x50, 0x44, 0x46);
            default -> noNullBytes(head);   // txt, log : texte brut
        };
    }

    private static boolean startsWith(byte[] head, int... expected) {
        if (head == null || head.length < expected.length) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            if ((head[i] & 0xFF) != expected[i]) {
                return false;
            }
        }
        return true;
    }

    private static boolean noNullBytes(byte[] head) {
        if (head == null) {
            return false;
        }
        for (byte b : head) {
            if (b == 0) {
                return false;
            }
        }
        return true;
    }
}
