-- Données de référence initiales (modifiables ensuite via l'API)
INSERT INTO departments (name, description) VALUES
    ('IT', 'Informatique, réseaux et systèmes'),
    ('Maintenance', 'Maintenance technique et équipements'),
    ('Administration', 'Services administratifs et généraux');

INSERT INTO skills (code, label) VALUES
    ('NETWORK_ADMINISTRATION', 'Administration réseau'),
    ('HARDWARE_REPAIR', 'Réparation matérielle'),
    ('SOFTWARE_SUPPORT', 'Support logiciel'),
    ('SERVER_ADMINISTRATION', 'Administration des serveurs'),
    ('DATABASE_ADMINISTRATION', 'Administration des bases de données'),
    ('SECURITY', 'Sécurité informatique'),
    ('ELECTRICAL_MAINTENANCE', 'Maintenance électrique'),
    ('BUILDING_MAINTENANCE', 'Maintenance des bâtiments');
