# Architecture de l'application TransLogix

TransLogix est une application de bureau JavaFX 21 (Java 21) de gestion des opérations de transport routier.
Le code est organisé en couches, par responsabilité. Chaque couche ne dépend que de la couche située sous elle.

![Architecture en couches de TransLogix](architecture-couches.png)

*Figure 1 : architecture en couches (source : `architecture-couches.puml`).*

## 1. Les couches

| Couche | Paquetage | Rôle |
|---|---|---|
| Présentation | `controller.<module>`, vues FXML et CSS | Affiche les données et transmet les actions de l'utilisateur. Un contrôleur ne contient aucune règle métier et n'accède jamais directement aux données. |
| Métier | `service` | Porte les règles de gestion : refus des affectations qui se chevauchent, cycle de vie des missions, facturation des seules missions livrées, TVA à 14 %, etc. Aucune dépendance à JavaFX ni à SQL. |
| Accès aux données | `dao` (interfaces), `dao.jdbc`, `dao.memory` | Chaque interface DAO possède deux implémentations : JDBC pour MySQL et une implémentation en mémoire. |
| Modèle | `model` | Quatorze classes métier et vingt énumérations, sans logique d'accès aux données. |

Le sens des appels est fixe : **contrôleur → service → DAO → JDBC ou mémoire**. Un service ne connaît que
l'interface du DAO : il fonctionne de la même manière avec MySQL ou en mémoire.

Lorsqu'une règle exige que la vérification et l'écriture forment un tout, le service passe par une
`UniteDeTravail`. Avec MySQL, il s'agit d'une transaction : création d'une mission avec verrouillage du
véhicule et du chauffeur, ou création d'une facture avec passage de la mission à l'état « Facturée ». En
mémoire, il s'agit d'un verrou commun à l'application. Deux dispatchers ne peuvent donc pas réserver le même
camion au même instant.

## 2. Assemblage au démarrage : `AppContext` et `Persistance`

`Persistance` choisit une seule fois, au démarrage, l'endroit où les données sont conservées :

- **MySQL** : la variable `DB_URL` est définie et la base répond ;
- **mémoire** : `DB_URL` n'est pas définie (démonstration sans Docker) ;
- **mémoire de secours** : `DB_URL` est définie mais la base est injoignable. L'application démarre quand même,
  explique la cause et signale que rien ne sera enregistré.

Le mode retenu est affiché dans la barre latérale.

`AppContext` est le **seul endroit** où les DAO et les services sont construits. Pour chaque module, il crée
le DAO JDBC si la base est disponible, sinon le DAO en mémoire :

```java
PERSISTANCE.connexion().<MissionDao>map(JdbcMissionDao::new).orElseGet(InMemoryMissionDao::new)
```

Les contrôleurs obtiennent les services auprès d'`AppContext` ; ils n'en créent jamais. Toutes les connexions
JDBC sont ouvertes par une seule classe, `ConnexionBase`.

## 3. Un seul schéma de base de données

La structure de la base est décrite dans un fichier unique, `src/main/resources/db/schema.sql` (quatorze
tables). `Persistance` l'applique à chaque démarrage en mode MySQL. Le script est idempotent
(`CREATE TABLE IF NOT EXISTS`) : il crée les tables manquantes sans toucher aux données existantes.
Seuls les bulletins de paie restent en mémoire à ce stade.

## 4. Tests

- **Tests de contrat des DAO.** Pour chaque DAO, une classe abstraite `XxxDaoContrat` décrit le comportement
  attendu. Elle est exécutée deux fois : sur l'implémentation en mémoire et sur l'implémentation JDBC. Les
  deux versions respectent donc exactement les mêmes règles. Les tests JDBC ne s'exécutent que si `DB_URL`
  est définie, et refusent toute base dont le nom ne se termine pas par `_test` : ils ne peuvent pas effacer
  les données de l'application.
- **Tests des services.** Les règles métier sont testées sur les DAO en mémoire, sans base de données.
- **Test d'architecture.** `ArchitectureTest` fait échouer la construction du projet si le code enfreint
  une règle de la section 1 : un contrôleur qui construit un DAO ou un service, du SQL en dehors de `dao.jdbc`,
  une connexion ouverte ailleurs que dans `ConnexionBase`.

Le pipeline d'intégration continue (GitHub Actions) exécute `./mvnw -B verify` avec une base MySQL de test,
à chaque pull request et à chaque modification de la branche principale.
