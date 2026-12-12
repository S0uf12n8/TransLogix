-- TransLogix: MySQL 8 schema. Every table of the application is defined here (14 tables).
-- A module that moves to MySQL only wires its JDBC DAO in AppContext: it does not add tables.
-- Idempotent: every statement can be replayed (CREATE TABLE IF NOT EXISTS, indexes declared inline).
-- Order: a table always comes after the tables it references; tests empty them in the reverse order.
-- Apply: mysql -h 127.0.0.1 -P 3307 -u translogix_user -p translogix_db < src/main/resources/db/schema.sql
-- Statements are separated by ';' at the end of a line (the test helper splits on that).

-- Admin: user accounts and audit log.
-- utf8mb4_0900_ai_ci compares case- and accent-insensitively: the UNIQUE email also refuses
-- "Sara@Translogix.ma" when "sara@translogix.ma" exists, and WHERE email = ? uses the index.
CREATE TABLE IF NOT EXISTS utilisateurs (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    nom               VARCHAR(80)  NOT NULL,
    prenom            VARCHAR(80)  NOT NULL,
    email             VARCHAR(190) NOT NULL,
    mot_de_passe_hash VARCHAR(255) NOT NULL,
    role              VARCHAR(20)  NOT NULL,
    actif             BOOLEAN      NOT NULL DEFAULT TRUE,
    CONSTRAINT pk_utilisateurs PRIMARY KEY (id),
    CONSTRAINT uk_utilisateurs_email UNIQUE (email),
    CONSTRAINT ck_utilisateurs_role CHECK (role IN ('GERANT', 'DISPATCHER', 'COMPTABLE', 'RH', 'CHAUFFEUR')),
    -- "Is there already a Gérant?" (UtilisateurService.gerantExistant) and role filters.
    INDEX idx_utilisateurs_role (role)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Append-only by design: AuditDao has no update/delete. In production, also
-- REVOKE UPDATE, DELETE ON translogix_db.audit_evenements FROM the application account.
CREATE TABLE IF NOT EXISTS audit_evenements (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    horodatage  DATETIME(6)  NOT NULL,
    utilisateur VARCHAR(150) NOT NULL,
    module      VARCHAR(60)  NOT NULL,
    action      VARCHAR(500) NOT NULL,
    resultat    VARCHAR(10)  NOT NULL,
    CONSTRAINT pk_audit_evenements PRIMARY KEY (id),
    CONSTRAINT ck_audit_resultat CHECK (resultat IN ('REUSSI', 'REFUSE')),
    -- Journal sorted by date and the period filter of the audit screen.
    INDEX idx_audit_horodatage (horodatage),
    -- Module filter combined with the period ("Utilisateurs" in November).
    INDEX idx_audit_module_horodatage (module, horodatage)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- RH: employees, compliance documents and leave requests. No StatutConformite column: the status is
-- computed by ConformiteService. No FK from employes.utilisateur_id to utilisateurs: accounts (admin) and
-- employees (RH) are managed separately. UNIQUE still enforces "one account = at most one employee"; NULL is allowed.
CREATE TABLE IF NOT EXISTS employes (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    matricule       VARCHAR(20)  NOT NULL,
    nom             VARCHAR(80)  NOT NULL,
    prenom          VARCHAR(80)  NOT NULL,
    cin             VARCHAR(20)  NOT NULL,
    cnss            VARCHAR(20)  NULL,
    poste           VARCHAR(30)  NOT NULL,
    type_contrat    VARCHAR(20)  NOT NULL,
    date_embauche   DATE         NOT NULL,
    actif           BOOLEAN      NOT NULL DEFAULT TRUE,
    utilisateur_id  BIGINT       NULL,
    CONSTRAINT pk_employes PRIMARY KEY (id),
    CONSTRAINT uk_employes_matricule UNIQUE (matricule),
    CONSTRAINT uk_employes_cin UNIQUE (cin),
    CONSTRAINT uk_employes_utilisateur_id UNIQUE (utilisateur_id),
    CONSTRAINT ck_employes_poste CHECK (poste IN ('CHAUFFEUR', 'ADMIN', 'COMPTABLE', 'DISPATCHER',
                                                 'AGENT_DEPOT', 'MECANICIEN', 'ADMINISTRATIF')),
    CONSTRAINT ck_employes_type_contrat CHECK (type_contrat IN ('CDI', 'CDD', 'ESSAI')),
    -- findByPoste and the post/active filters of the RH screen.
    INDEX idx_employes_poste (poste),
    INDEX idx_employes_actif_poste (actif, poste),
    INDEX idx_employes_type_contrat (type_contrat)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS documents_conformite (
    id               BIGINT      NOT NULL AUTO_INCREMENT,
    employe_id       BIGINT      NOT NULL,
    type_document    VARCHAR(30) NOT NULL,
    numero           VARCHAR(50) NULL,
    categorie        VARCHAR(10) NULL,
    date_expiration  DATE        NOT NULL,
    CONSTRAINT pk_documents_conformite PRIMARY KEY (id),
    CONSTRAINT ck_documents_conformite_type_document
        CHECK (type_document IN ('PERMIS', 'FIMC', 'VISITE_MEDICALE')),
    CONSTRAINT fk_documents_conformite_employe_id FOREIGN KEY (employe_id) REFERENCES employes (id),
    -- findByEmploye / document(employeId, type) and the expiry-ordered alerts.
    INDEX idx_documents_conformite_employe_type (employe_id, type_document),
    INDEX idx_documents_conformite_type_document (type_document),
    INDEX idx_documents_conformite_date_expiration (date_expiration)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- One row per DemandeConge. nb_jours is computed by CongeService (working days), never typed by the user.
-- The overlap rules (creation, approval, mission assignment) stay in the services.
CREATE TABLE IF NOT EXISTS conges (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    employe_id    BIGINT       NOT NULL,
    type          VARCHAR(20)  NOT NULL,
    date_debut    DATE         NOT NULL,
    date_fin      DATE         NOT NULL,
    nb_jours      INT          NOT NULL,
    statut        VARCHAR(15)  NOT NULL DEFAULT 'EN_ATTENTE',
    motif         VARCHAR(500) NULL,
    date_demande  DATE         NOT NULL,
    CONSTRAINT pk_conges PRIMARY KEY (id),
    CONSTRAINT ck_conges_type CHECK (type IN ('PAYE', 'MALADIE', 'EXCEPTIONNEL', 'SANS_SOLDE')),
    CONSTRAINT ck_conges_statut CHECK (statut IN ('EN_ATTENTE', 'APPROUVE', 'REFUSE')),
    CONSTRAINT ck_conges_periode CHECK (date_fin >= date_debut),
    CONSTRAINT ck_conges_nb_jours CHECK (nb_jours > 0),
    CONSTRAINT fk_conges_employe_id FOREIGN KEY (employe_id) REFERENCES employes (id),
    -- findByEmploye (overlap checks) and findByStatut (counters of the leave page).
    INDEX idx_conges_employe_date_debut (employe_id, date_debut),
    INDEX idx_conges_statut (statut)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Comptable: clients (a mission and an invoice always point to one).
CREATE TABLE IF NOT EXISTS clients (
    id                   BIGINT       NOT NULL AUTO_INCREMENT,
    nom                  VARCHAR(120) NOT NULL,
    ice                  VARCHAR(15)  NULL,
    telephone            VARCHAR(30)  NULL,
    email                VARCHAR(190) NULL,
    adresse              VARCHAR(255) NULL,
    delai_paiement_jours INT          NOT NULL DEFAULT 30,
    CONSTRAINT pk_clients PRIMARY KEY (id),
    CONSTRAINT uk_clients_ice UNIQUE (ice),
    CONSTRAINT ck_clients_delai_paiement_jours CHECK (delai_paiement_jours >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Dispatcher: the fleet and the transport orders. vehicules must exist before missions (foreign key).
CREATE TABLE IF NOT EXISTS vehicules (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    matricule         VARCHAR(20)   NOT NULL,
    marque            VARCHAR(80)   NULL,
    modele            VARCHAR(80)   NULL,
    capacite_tonnes   DECIMAL(10,2) NOT NULL,
    statut            VARCHAR(20)   NOT NULL DEFAULT 'EN_SERVICE',
    CONSTRAINT pk_vehicules PRIMARY KEY (id),
    CONSTRAINT uk_vehicules_matricule UNIQUE (matricule),
    CONSTRAINT ck_vehicules_statut CHECK (statut IN ('EN_SERVICE', 'MAINTENANCE', 'HORS_SERVICE')),
    CONSTRAINT ck_vehicules_capacite CHECK (capacite_tonnes > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS missions (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    reference         VARCHAR(40)   NOT NULL,
    client_id         BIGINT        NOT NULL,
    vehicule_id       BIGINT        NOT NULL,
    chauffeur_id      BIGINT        NOT NULL,
    ville_depart      VARCHAR(120)  NOT NULL,
    ville_arrivee     VARCHAR(120)  NOT NULL,
    cargaison         VARCHAR(255)  NULL,
    poids_tonnes      DECIMAL(10,2) NOT NULL,
    date_debut        DATETIME      NOT NULL,
    date_fin          DATETIME      NOT NULL,
    statut            VARCHAR(20)   NOT NULL DEFAULT 'PLANIFIEE',
    CONSTRAINT pk_missions PRIMARY KEY (id),
    CONSTRAINT uk_missions_reference UNIQUE (reference),
    CONSTRAINT ck_missions_statut CHECK (statut IN
        ('PLANIFIEE', 'EN_COURS', 'LIVREE', 'FACTUREE', 'ANNULEE')),
    CONSTRAINT ck_missions_poids CHECK (poids_tonnes > 0),
    CONSTRAINT fk_missions_client_id FOREIGN KEY (client_id) REFERENCES clients (id),
    CONSTRAINT fk_missions_vehicule_id FOREIGN KEY (vehicule_id) REFERENCES vehicules (id),
    CONSTRAINT fk_missions_chauffeur_id FOREIGN KEY (chauffeur_id) REFERENCES employes (id),
    -- The overlap check reads one vehicle / one driver over a period: both indexes serve it.
    INDEX idx_missions_vehicule_date_debut (vehicule_id, date_debut),
    INDEX idx_missions_chauffeur_date_debut (chauffeur_id, date_debut),
    INDEX idx_missions_statut (statut)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Comptable: invoices and payments. factures.mission_id has no FOREIGN KEY yet: until missions are saved
-- in MySQL (#78), invoices point to missions that only exist in memory. UNIQUE still enforces one invoice
-- per mission. The key is added with the invoices work (#76), which needs a one-time reset of local databases.
CREATE TABLE IF NOT EXISTS factures (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    numero           VARCHAR(40)   NOT NULL,
    client_id        BIGINT        NOT NULL,
    mission_id       BIGINT        NULL,
    reference_trajet VARCHAR(120)  NULL,
    montant_ht       DECIMAL(12,2) NOT NULL,
    taux_tva         DECIMAL(5,2)  NOT NULL,
    montant_tva      DECIMAL(12,2) NOT NULL,
    montant_ttc      DECIMAL(12,2) NOT NULL,
    date_emission    DATE          NOT NULL,
    date_echeance    DATE          NOT NULL,
    statut           VARCHAR(20)   NOT NULL DEFAULT 'EN_ATTENTE',
    CONSTRAINT pk_factures PRIMARY KEY (id),
    CONSTRAINT uk_factures_numero UNIQUE (numero),
    CONSTRAINT uk_factures_mission_id UNIQUE (mission_id),
    CONSTRAINT ck_factures_statut CHECK (statut IN ('EN_ATTENTE', 'PAYEE', 'ANNULEE')),
    CONSTRAINT ck_factures_montants CHECK (montant_ht >= 0 AND taux_tva >= 0
        AND montant_tva >= 0 AND montant_ttc >= 0),
    CONSTRAINT fk_factures_client_id FOREIGN KEY (client_id) REFERENCES clients (id),
    INDEX idx_factures_date_emission (date_emission),
    INDEX idx_factures_statut (statut),
    INDEX idx_factures_client_id (client_id),
    INDEX idx_factures_montant_ttc (montant_ttc)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS paiements (
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    facture_id BIGINT      NOT NULL,
    mode       VARCHAR(25) NOT NULL,
    reference  VARCHAR(80) NULL,
    date       DATE        NOT NULL,
    CONSTRAINT pk_paiements PRIMARY KEY (id),
    CONSTRAINT ck_paiements_mode CHECK (mode IN ('VIREMENT', 'CHEQUE', 'EFFET_DE_COMMERCE')),
    CONSTRAINT fk_paiements_facture_id FOREIGN KEY (facture_id) REFERENCES factures (id),
    INDEX idx_paiements_facture_id (facture_id),
    INDEX idx_paiements_date (date)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Comptable: driver expenses awaiting approval. Already saved in MySQL while missions are still in memory,
-- so mission_id and chauffeur_id have no FOREIGN KEY yet (same plan as factures.mission_id); the service
-- checks both ids against the real services before inserting.
CREATE TABLE IF NOT EXISTS depenses (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    mission_id   BIGINT        NOT NULL,
    chauffeur_id BIGINT        NOT NULL,
    type         VARCHAR(20)   NOT NULL,
    station      VARCHAR(120)  NOT NULL,
    montant      DECIMAL(12,2) NOT NULL,
    litres       DECIMAL(10,2) NULL,
    date         DATE          NOT NULL,
    statut       VARCHAR(15)   NOT NULL DEFAULT 'EN_ATTENTE',
    motif_refus  VARCHAR(500)  NULL,
    CONSTRAINT pk_depenses PRIMARY KEY (id),
    CONSTRAINT ck_depenses_type CHECK (type IN ('CARBURANT', 'PEAGE', 'REPAS', 'HEBERGEMENT', 'AUTRE')),
    CONSTRAINT ck_depenses_statut CHECK (statut IN ('EN_ATTENTE', 'VALIDEE', 'REFUSEE')),
    CONSTRAINT ck_depenses_montant CHECK (montant > 0),
    CONSTRAINT ck_depenses_litres CHECK (litres IS NULL OR litres >= 0),
    INDEX idx_depenses_statut (statut),
    INDEX idx_depenses_date (date),
    INDEX idx_depenses_mission_id (mission_id),
    INDEX idx_depenses_chauffeur_id (chauffeur_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Dispatcher: fuel vouchers, issued by BonCarburantService for a mission in progress only.
-- Columns match JdbcBonCarburantDao; the vehicle and driver are copied from the mission.
CREATE TABLE IF NOT EXISTS bons_carburant (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    reference     VARCHAR(40)   NOT NULL,
    mission_id    BIGINT        NOT NULL,
    vehicule_id   BIGINT        NOT NULL,
    chauffeur_id  BIGINT        NOT NULL,
    station       VARCHAR(120)  NOT NULL,
    litres        DECIMAL(10,2) NOT NULL,
    montant       DECIMAL(12,2) NOT NULL,
    date_bon      DATE          NOT NULL,
    statut        VARCHAR(20)   NOT NULL DEFAULT 'VALIDE',
    CONSTRAINT pk_bons_carburant PRIMARY KEY (id),
    CONSTRAINT uk_bons_carburant_reference UNIQUE (reference),
    CONSTRAINT ck_bons_carburant_statut CHECK (statut IN ('VALIDE', 'EN_ATTENTE_RECU')),
    CONSTRAINT ck_bons_carburant_quantites CHECK (litres > 0 AND montant > 0),
    CONSTRAINT fk_bons_carburant_mission_id FOREIGN KEY (mission_id) REFERENCES missions (id),
    CONSTRAINT fk_bons_carburant_vehicule_id FOREIGN KEY (vehicule_id) REFERENCES vehicules (id),
    CONSTRAINT fk_bons_carburant_chauffeur_id FOREIGN KEY (chauffeur_id) REFERENCES employes (id),
    -- findByMission and the list sorted by date.
    INDEX idx_bons_carburant_mission_id (mission_id),
    INDEX idx_bons_carburant_date_bon (date_bon)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Dispatcher: road incidents, declared by IncidentService for a planned or in-progress mission.
-- Columns match JdbcIncidentDao.
CREATE TABLE IF NOT EXISTS incidents (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    reference         VARCHAR(40)   NOT NULL,
    mission_id        BIGINT        NOT NULL,
    type              VARCHAR(20)   NOT NULL,
    gravite           VARCHAR(15)   NOT NULL,
    description       VARCHAR(1000) NOT NULL,
    localisation      VARCHAR(255)  NOT NULL,
    date_signalement  DATETIME      NOT NULL,
    statut            VARCHAR(15)   NOT NULL DEFAULT 'OUVERT',
    CONSTRAINT pk_incidents PRIMARY KEY (id),
    CONSTRAINT uk_incidents_reference UNIQUE (reference),
    CONSTRAINT ck_incidents_type CHECK (type IN ('PANNE', 'ACCIDENT', 'RETARD', 'AUTRE')),
    CONSTRAINT ck_incidents_gravite CHECK (gravite IN ('FAIBLE', 'MOYENNE', 'URGENTE')),
    CONSTRAINT ck_incidents_statut CHECK (statut IN ('OUVERT', 'RESOLU')),
    CONSTRAINT fk_incidents_mission_id FOREIGN KEY (mission_id) REFERENCES missions (id),
    -- findByMission and the list sorted by date.
    INDEX idx_incidents_mission_id (mission_id),
    INDEX idx_incidents_date_signalement (date_signalement)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Comptable: employee payroll records (one per employee and month), written by PaieService. Append-only:
-- a record is created EN_ATTENTE, then VALIDEE, then PAYEE; it is never deleted. net is computed by the
-- service (base + primes - deductions), never typed by the user. Columns match JdbcPaieDao.
CREATE TABLE IF NOT EXISTS paies (
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    numero         VARCHAR(30)   NOT NULL,
    employe_id     BIGINT        NOT NULL,
    periode        CHAR(7)       NOT NULL,
    salaire_base   DECIMAL(12,2) NOT NULL,
    primes         DECIMAL(12,2) NOT NULL DEFAULT 0,
    deductions     DECIMAL(12,2) NOT NULL DEFAULT 0,
    net            DECIMAL(12,2) NOT NULL,
    date_paiement  DATE          NULL,
    mode_paiement  VARCHAR(15)   NULL,
    reference      VARCHAR(60)   NULL,
    statut         VARCHAR(15)   NOT NULL DEFAULT 'EN_ATTENTE',
    CONSTRAINT pk_paies PRIMARY KEY (id),
    CONSTRAINT uk_paies_numero UNIQUE (numero),
    -- One record per employee and month (PaieService checks it first, the key is the last guard).
    CONSTRAINT uk_paies_employe_periode UNIQUE (employe_id, periode),
    -- A payment reference is used once; NULL (not paid yet) is allowed many times.
    CONSTRAINT uk_paies_reference UNIQUE (reference),
    CONSTRAINT ck_paies_periode CHECK (periode REGEXP '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    CONSTRAINT ck_paies_statut CHECK (statut IN ('EN_ATTENTE', 'VALIDEE', 'PAYEE')),
    CONSTRAINT ck_paies_mode_paiement CHECK (mode_paiement IS NULL OR mode_paiement IN ('VIREMENT', 'CHEQUE', 'ESPECES')),
    CONSTRAINT ck_paies_montants CHECK (salaire_base > 0 AND primes >= 0 AND deductions >= 0 AND net > 0),
    CONSTRAINT fk_paies_employe_id FOREIGN KEY (employe_id) REFERENCES employes (id),
    INDEX idx_paies_periode (periode),
    INDEX idx_paies_statut (statut)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Upgrades of databases created by an older version of this file. CREATE TABLE IF NOT EXISTS leaves an
-- existing table as it is, so a rule that changed is replaced here (these run after every CREATE).
-- Job titles: the four RH titles were added to ck_employes_poste. Without this, a database created
-- before refuses them and the demo seed stops the app at start-up. Keep the list equal to the one above.
ALTER TABLE employes DROP CHECK ck_employes_poste;
ALTER TABLE employes ADD CONSTRAINT ck_employes_poste CHECK (poste IN ('CHAUFFEUR', 'ADMIN', 'COMPTABLE',
    'DISPATCHER', 'AGENT_DEPOT', 'MECANICIEN', 'ADMINISTRATIF'));
