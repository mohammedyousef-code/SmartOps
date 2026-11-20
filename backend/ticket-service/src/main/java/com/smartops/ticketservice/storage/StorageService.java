package com.smartops.ticketservice.storage;

import org.springframework.core.io.Resource;

import java.io.InputStream;

/** Abstraction du stockage : disque local en développement, S3 après le déploiement AWS. */
public interface StorageService {

    /** Enregistre le contenu et renvoie la clé de stockage (jamais le nom d'origine). */
    String store(Long ticketId, InputStream content);

    Resource load(String storageKey);
}
