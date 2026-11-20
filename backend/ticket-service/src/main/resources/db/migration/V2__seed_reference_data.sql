-- Catégories prévues au cahier des charges, avec la compétence principale associée
INSERT INTO categories (code, name, required_skill_code) VALUES
    ('NETWORK',    'Problèmes réseau',          'NETWORK_ADMINISTRATION'),
    ('HARDWARE',   'Problèmes matériels',       'HARDWARE_REPAIR'),
    ('SOFTWARE',   'Problèmes logiciels',       'SOFTWARE_SUPPORT'),
    ('SERVER',     'Incidents serveurs',        'SERVER_ADMINISTRATION'),
    ('ELECTRICAL', 'Problèmes électriques',     'ELECTRICAL_MAINTENANCE'),
    ('BUILDING',   'Maintenance des bâtiments', 'BUILDING_MAINTENANCE'),
    ('EQUIPMENT',  'Pannes d''équipement',      'HARDWARE_REPAIR'),
    ('OTHER',      'Autres demandes',           NULL);

-- SLA par défaut (modifiables par l'administrateur)
INSERT INTO sla_policies (priority, response_minutes, resolution_minutes, warning_threshold_pct) VALUES
    ('CRITICAL', 15,   240,  80),
    ('HIGH',     60,   480,  80),
    ('MEDIUM',   240,  1440, 80),
    ('LOW',      480,  4320, 80);
