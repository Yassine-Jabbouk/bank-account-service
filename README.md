# E-Bank Microservices — crédit, Kafka Streams, Keycloak, chatbot Telegram (MCP)

Application bancaire en microservices (Spring Cloud, Spring AI, MCP, Angular). Cette version ajoute :

- **credit-service** : demandes de crédit avec sa propre base, déposées depuis **Angular** ou depuis **Telegram via MCP**,
  traitées par un conseiller (accepter / refuser avec motif).
- **analytics-service** : indicateurs des opérations bancaires calculés en temps réel avec **Kafka Streams**
  à partir des événements publiés par **ebank-service**, poussés au tableau de bord Angular (server-sent events).
- **Keycloak** : connexion Angular en OpenID Connect (PKCE), API protégées en OAuth 2.0 (Spring Security), droits appliqués côté serveur.
- **Extension choisie : suivi des demandes via Telegram** — outil MCP `listMyCreditRequests`.

Le schéma d'architecture (deux parcours de dépôt, rôle de Keycloak, appel MCP) est dans
[docs/architecture.md](docs/architecture.md).

```mermaid
flowchart LR
    A[Angular :4200<br/>Client / Conseiller] -- Bearer JWT --> G[API Gateway :9999]
    KC[(Keycloak :8080)] -.-> A
    KC -.-> G
    G --> C[customer-service :8056]
    G --> E[ebank-service :8059]
    G --> CR[credit-service :8060]
    G --> AN[analytics-service :8061]
    E --> C
    CR --> DB[(BD Crédit)]
    E -- bank-operations --> K[[Kafka]] --> AN
    T[Telegram] <--> BOT[ebank-bot :8058<br/>Bot API + Chatbot IA] <--> L((LLM))
    BOT -- MCP + jeton BOT --> CR
```

## Captures d'écran

| Connexion Keycloak (OpenID Connect) | Accueil client |
|---|---|
| ![Connexion Keycloak](docs/screenshots/01-keycloak-login.png) | ![Accueil client](docs/screenshots/02-client-home.png) |
| **Dépôt d'une demande : récapitulatif et confirmation** | **Espace client : mes demandes et association Telegram** |
| ![Nouvelle demande](docs/screenshots/03-client-new-request-confirm.png) | ![Mes demandes](docs/screenshots/04-client-my-requests.png) |
| **Conseiller : traitement d'une demande avec motif** | **Conseiller : tableau de bord des demandes** |
| ![Demandes conseiller](docs/screenshots/05-advisor-requests.png) | ![Tableau de bord](docs/screenshots/06-advisor-credit-dashboard.png) |

**Conseiller : opérations bancaires en temps réel (Kafka Streams, mises à jour poussées par SSE)**

![Opérations temps réel](docs/screenshots/07-advisor-realtime-operations.png)

## Modules

| Module | Port | Rôle |
|---|---|---|
| `discovery-service` | 8761 | Annuaire Eureka |
| `gateway-service` | 9999 | Spring Cloud Gateway, routage `/{SERVICE-ID}/**` via Eureka, CORS, relais du jeton |
| `customer-service` | 8056 | Clients (JPA + H2), outils MCP |
| `ebank-service` | 8059 | Comptes et **opérations** ; publie chaque opération dans le topic Kafka `bank-operations` |
| `credit-service` | 8060 | **Demandes de crédit** (H2 fichier `./data/credit-db`), API REST + **serveur MCP** réservé au chatbot |
| `analytics-service` | 8061 | **Kafka Streams** : nombre d'opérations, cumul débits/crédits par compte et par période (fenêtres d'1 min) |
| `ebank-bot` | 8058 | Chatbot IA (Spring AI + OpenAI) : chat web, Discord et **Telegram** (crédit) |
| `angular-front` | 4200 | Interface client et conseiller |
| Keycloak / Kafka | 8080 / 9092 | Lancés par `docker compose` (+ Kafka UI sur 8090) |

## Prérequis

- JDK 21+, Maven (le wrapper `mvnw` est fourni)
- Node.js 20+ et npm
- Docker Desktop (Keycloak et Kafka)
- Une clé OpenAI (`OPENAI_API_KEY`) pour le chatbot
- Un bot Telegram : créez-le avec [@BotFather](https://t.me/BotFather) (`/newbot`) et récupérez son jeton (`TELEGRAM_BOT_TOKEN`)
- Optionnel : le bot Discord existant est désactivé par défaut. Pour l'activer, lancez `ebank-bot` avec le profil
  Spring `discord` et un `DISCORD_TOKEN` valide (intent *Message Content*)

## Lancement

### 1. Infrastructure (Keycloak + Kafka)

```powershell
docker compose up -d
```

Keycloak importe automatiquement le realm `ebank-realm` ([keycloak/ebank-realm.json](keycloak/ebank-realm.json)) :
rôles, clients `ebank-angular` / `ebank-bot` et comptes de démonstration. Console d'administration :
http://localhost:8080 (admin / admin). Attendez qu'elle réponde avant de lancer les services.

### 2. Variables d'environnement du chatbot

```powershell
setx OPENAI_API_KEY "votre-cle"
setx TELEGRAM_BOT_TOKEN "jeton-botfather"
setx DISCORD_TOKEN "jeton-discord"
```

Rouvrez ensuite le terminal / l'IDE. Sans `TELEGRAM_BOT_TOKEN`, le bot Telegram est simplement désactivé.

### 3. Microservices (dans cet ordre)

```powershell
./mvnw clean package -DskipTests
./mvnw -pl discovery-service spring-boot:run
./mvnw -pl customer-service spring-boot:run
./mvnw -pl ebank-service spring-boot:run
./mvnw -pl credit-service spring-boot:run
./mvnw -pl analytics-service spring-boot:run
./mvnw -pl ebank-bot spring-boot:run
./mvnw -pl gateway-service spring-boot:run
```

(un terminal par service, ou lancez les classes `*Application` depuis l'IDE). `customer-service` doit être
enregistré dans Eureka avant `ebank-service`, qui crée des comptes de test au démarrage.

### 4. Angular

```powershell
cd angular-front
npm install
npm start
```

Ouvrez http://localhost:4200 : vous êtes redirigé vers la page de connexion Keycloak.

## Comptes de démonstration (données fictives)

| Utilisateur | Mot de passe | Rôle | Nom |
|---|---|---|---|
| `client1` | `client1` | CLIENT | Sara Bennani |
| `client2` | `client2` | CLIENT | Omar Alaoui |
| `conseiller1` | `conseiller1` | CONSEILLER | Nadia Conseil |
| client `ebank-bot` | secret `ebank-bot-secret` | BOT (service account) | chatbot |

Ces valeurs sont réservées à la démonstration locale.

## API du service crédit (via la gateway : `http://localhost:9999/CREDIT-SERVICE`)

| Méthode | Chemin | Rôle | Description |
|---|---|---|---|
| POST | `/api/credit-requests` | CLIENT | Dépose une demande `{amount, durationMonths}` → référence, statut `PENDING` |
| GET | `/api/credit-requests/mine` | CLIENT | Ses demandes (Web et Telegram) |
| GET | `/api/credit-requests/{ref}` | CLIENT propriétaire ou CONSEILLER | Détail (403 pour un autre client) |
| GET | `/api/credit-requests?from&to&status` | CONSEILLER | Toutes les demandes, filtre sur la période de dépôt |
| PUT | `/api/credit-requests/{ref}/decision` | CONSEILLER | `{decision: ACCEPT\|REJECT, reason}` ; 409 si déjà traitée |
| GET | `/api/credit-requests/stats?from&to` | CONSEILLER | En attente / acceptées / refusées, délai moyen dépôt → décision, répartition par canal |
| POST / GET / DELETE | `/api/telegram/link-code`, `/api/telegram/link` | CLIENT | Association du compte Telegram |
| POST | `/mcp` | BOT | Serveur MCP (outils ci-dessous) |

Règles de validation (identiques pour les deux canaux) : montant de 1 000 à 1 000 000 MAD (2 décimales max),
durée de 6 à 360 mois. L'identité du client vient toujours du jeton (Angular) ou de l'association Telegram vérifiée (MCP),
jamais du corps de la requête.

**Outils MCP du service crédit** : `linkTelegramAccount`, `getLinkedClient`, `validateCreditRequest`,
`submitCreditRequest`, `listMyCreditRequests` (extension « suivi »).

## Tests de l'API avec Swagger

Swagger UI du service crédit : http://localhost:8060/swagger-ui/index.html. Le bouton **Authorize** attend un jeton d'accès Keycloak (sans le préfixe `Bearer`). Exemple PowerShell pour copier celui de `client1` :

```powershell
(Invoke-RestMethod -Method Post http://localhost:8080/realms/ebank-realm/protocol/openid-connect/token -Body @{grant_type='password'; client_id='ebank-angular'; username='client1'; password='client1'}).access_token | Set-Clipboard
```

Les captures ont été prises sur une instance de test (port 18060) ; le jeton y est masqué.

![Vue d'ensemble de l'API](docs/screenshots/swagger/01-api-overview.png)

| Test | Utilisateur | Résultat | Capture |
|---|---|---|---|
| Déposer une demande valide | client1 | 201, statut `PENDING` | [voir](docs/screenshots/swagger/02-submit-201.png) |
| Déposer un montant trop faible (10 MAD) | client1 | 400 | [voir](docs/screenshots/swagger/03-invalid-amount-400.png) |
| Lister ses demandes sans jeton | aucun | 401 | [voir](docs/screenshots/swagger/04-no-token-401.png) |
| Lire la demande d'un autre client | client2 | 403 | [voir](docs/screenshots/swagger/05-other-client-403.png) |
| Décider en tant que client | client1 | 403 | [voir](docs/screenshots/swagger/06-client-decision-403.png) |
| Accepter une demande avec motif | conseiller1 | 200, statut `ACCEPTED` | [voir](docs/screenshots/swagger/07-advisor-decision-200.png) |
| Décider une deuxième fois | conseiller1 | 409 | [voir](docs/screenshots/swagger/08-second-decision-409.png) |

**Dépôt d'une demande (201)**

![Dépôt d'une demande](docs/screenshots/swagger/02-submit-201.png)

**Décision du conseiller (200)**

![Décision du conseiller](docs/screenshots/swagger/07-advisor-decision-200.png)

## Utilisation du chatbot Telegram

1. Dans Angular (client1) → **Mes demandes** → **Générer un code de liaison**.
2. Dans Telegram, envoyez au bot : `/link CODE`.
3. Écrivez par exemple « Je voudrais un crédit de 80000 MAD sur 36 mois ». Le bot récapitule et affiche
   **✅ Confirmer / ❌ Annuler**. Seul le clic sur « Confirmer » appelle l'outil MCP `submitCreditRequest`
   et renvoie la référence.
4. « Où en sont mes demandes ? » → outil MCP `listMyCreditRequests`.
5. `/annuler` abandonne la demande en préparation.

## Scénarios de démonstration

1. **Deux dépôts, même client**
   - Angular, `client1` : *Demander un crédit* → 50000 MAD / 24 mois → *Continuer* → *Confirmer le dépôt* → référence `CR-…`.
   - Telegram (associé à `client1`) : 80000 MAD / 36 mois → *Confirmer* → référence `CR-…`.
   - *Mes demandes* (client1) affiche les deux, avec le canal Web / Telegram.
2. **Traitement par le conseiller** : `conseiller1` → *Demandes* → les deux apparaissent ; *Traiter* celle de Telegram,
   saisir un motif, *Accepter* (ou *Refuser*).
3. **Mise à jour** : *Tableau de bord* (conseiller) — compteurs et délai moyen changent ; *Mes demandes* (client1) —
   le statut et le motif s'affichent (rafraîchissement automatique toutes les 5 s). Une seconde décision renvoie 409.
4. **Droits côté serveur** (PowerShell, jetons obtenus directement auprès de Keycloak) :

   ```powershell
   function Get-Token($u) { (Invoke-RestMethod -Method Post -Uri http://localhost:8080/realms/ebank-realm/protocol/openid-connect/token -Body @{grant_type='password'; client_id='ebank-angular'; username=$u; password=$u}).access_token }
   $c1 = Get-Token client1; $c2 = Get-Token client2
   $ref = (Invoke-RestMethod -Uri http://localhost:9999/CREDIT-SERVICE/api/credit-requests/mine -Headers @{Authorization="Bearer $c1"})[0].reference
   # un autre client ne peut pas lire la demande -> 403
   Invoke-WebRequest -Uri "http://localhost:9999/CREDIT-SERVICE/api/credit-requests/$ref" -Headers @{Authorization="Bearer $c2"}
   # un client n'accède pas au tableau de bord -> 403
   Invoke-WebRequest -Uri http://localhost:9999/CREDIT-SERVICE/api/credit-requests/stats -Headers @{Authorization="Bearer $c1"}
   # un client ne peut pas décider -> 403
   Invoke-WebRequest -Method Put -Uri "http://localhost:9999/CREDIT-SERVICE/api/credit-requests/$ref/decision" -ContentType 'application/json' -Body '{"decision":"ACCEPT","reason":"test"}' -Headers @{Authorization="Bearer $c1"}
   ```

   Ces règles sont aussi couvertes par le test `credit-service/src/test/.../CreditSecurityTest.java`
   (`./mvnw -pl credit-service test`).
5. **Dépôt Telegram interrompu** : donnez un montant et une durée, puis ne cliquez pas sur « Confirmer »
   (cliquez « Annuler », envoyez `/annuler`, attendez 10 min ou redémarrez le bot). Aucune nouvelle demande dans
   *Mes demandes* ni chez le conseiller : le brouillon n'existe que dans la mémoire du bot.
6. **Opérations en temps réel (Kafka)** : `conseiller1` → *Opérations temps réel* → *Simuler 20 opérations* (ou
   `POST /EBANK-SERVICE/accounts/{id}/operations` avec `{type: DEBIT|CREDIT, amount}`). Les compteurs par compte et
   par période s'actualisent sans recharger la page. Les messages sont visibles dans Kafka UI : http://localhost:8090.
7. **Extension — suivi Telegram** : après la décision du conseiller, demandez au bot « où en sont mes demandes ? » :
   il appelle `listMyCreditRequests` et affiche le statut et le motif.

## Kafka Streams (analytics-service)

`ebank-service` publie après commit, dans `bank-operations` (clé = id du compte), un événement
`{operationId, accountId, customerId, type, amount, balanceAfter, date}`.
`analytics-service` construit deux tables :

- `account-totals` : par compte, nombre d'opérations, nombre et cumul des débits et des crédits ;
- `account-window-stats` : la même chose par compte **et par période** (fenêtres fixes, `analytics.window-size`, 1 min par défaut).

Chaque mise à jour est poussée aux tableaux de bord ouverts (`GET /api/analytics/stream`, SSE) ; les valeurs
courantes sont lisibles par requêtes interactives (`/api/analytics/accounts`, `/api/analytics/periods`).
Test : `./mvnw -pl analytics-service test` (TopologyTestDriver, sans broker).

## Autres URL utiles

| URL | Description |
|---|---|
| http://localhost:8761 | Eureka |
| http://localhost:8060/swagger-ui/index.html | Swagger du service crédit |
| http://localhost:8060/h2-console | BD Crédit (`jdbc:h2:file:./data/credit-db`, `sa`, sans mot de passe) |
| http://localhost:8090 | Kafka UI |
| http://localhost:8080 | Keycloak |

## Remarques

- L'endpoint `/mcp` d'`ebank-service` et de `customer-service` reste ouvert pour le chatbot web existant ; le serveur
  MCP du **service crédit**, lui, exige un jeton Keycloak avec le rôle `BOT`.
- Pour simuler une panne : arrêtez `credit-service` puis confirmez une demande dans Telegram ; le bot répond
  « service crédit momentanément indisponible » et le journal d'`ebank-bot` indique l'appel MCP en échec et sa durée.
