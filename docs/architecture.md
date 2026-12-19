# Architecture — demandes de crédit, Kafka et Keycloak

## Vue d'ensemble

```mermaid
flowchart LR
    subgraph Front["Angular :4200"]
        CL[Espace client]
        CO[Espace conseiller]
    end
    KC[(Keycloak :8080<br/>realm ebank-realm)]
    GW[API Gateway :9999]
    CS[customer-service :8056]
    ES[ebank-service :8059]
    CR[credit-service :8060]
    DB[(BD Crédit<br/>H2 fichier)]
    K[[Kafka<br/>topic bank-operations]]
    AN[analytics-service :8061<br/>Kafka Streams]
    DS[(discovery-service<br/>Eureka :8761)]

    TG[Telegram] <--> BOT[Bot API<br/>long polling]
    BOT <--> IA[Chatbot IA<br/>ebank-bot :8058]
    IA <--> LLM((LLM))
    IA -- "outils MCP<br/>+ jeton BOT" --> CR

    CL -- "OIDC code + PKCE" --> KC
    CO -- "OIDC code + PKCE" --> KC
    IA -- "client credentials" --> KC
    Front -- "Bearer JWT" --> GW
    GW --> CS & ES & CR & AN
    ES --> CS
    CR --> DB
    ES -- "événement opération" --> K --> AN
    AN -- "SSE" --> GW
    CR -. "vérifie JWT (clés publiques)" .-> KC
    ES -. "vérifie JWT" .-> KC
    AN -. "vérifie JWT" .-> KC
    GW -. découverte .-> DS
```

## Parcours 1 — dépôt depuis Angular

```mermaid
sequenceDiagram
    actor C as Client (client1)
    participant A as Angular
    participant KC as Keycloak
    participant G as API Gateway
    participant CR as credit-service
    C->>A: ouvre l'application
    A->>KC: redirection OIDC (authorization code + PKCE)
    KC-->>A: access token (realm_access.roles = CLIENT)
    C->>A: montant + durée, puis « Confirmer le dépôt »
    A->>G: POST /CREDIT-SERVICE/api/credit-requests (Bearer JWT)
    G->>CR: POST /api/credit-requests
    CR->>CR: vérifie la signature du JWT, rôle CLIENT,<br/>valide montant/durée, identité = sub du jeton
    CR-->>A: 201 {reference: CR-…, status: PENDING, channel: WEB}
    A-->>C: affiche la référence
```

## Parcours 2 — dépôt depuis Telegram via MCP

```mermaid
sequenceDiagram
    actor C as Client (client1)
    participant A as Angular
    participant T as Telegram
    participant B as ebank-bot (Bot API + Chatbot IA)
    participant L as LLM
    participant KC as Keycloak
    participant CR as credit-service (serveur MCP)
    Note over C,CR: 1) Association du compte Telegram (une seule fois)
    C->>A: « Générer un code de liaison » (session authentifiée)
    A->>CR: POST /api/telegram/link-code (JWT client)
    CR-->>A: code à usage unique (10 min)
    C->>T: /link CODE
    T->>B: update (chatId)
    B->>KC: client_credentials (ebank-bot)
    KC-->>B: jeton avec rôle BOT
    B->>CR: MCP linkTelegramAccount(code, chatId)
    CR-->>B: chat associé à l'identité Keycloak du client
    Note over C,CR: 2) Dépôt
    C->>T: « Je veux 80000 MAD sur 36 mois »
    T->>B: update
    B->>L: message + outils (prepareCreditRequest, getMyCreditRequests)
    L->>B: appel prepareCreditRequest(80000, 36)
    B->>CR: MCP getLinkedClient(chatId) + validateCreditRequest(…)
    B->>B: brouillon en mémoire (rien n'est enregistré)
    B->>T: récapitulatif + boutons ✅ Confirmer / ❌ Annuler
    alt le client clique « Confirmer »
        C->>T: ✅ Confirmer
        T->>B: callback
        B->>CR: MCP submitCreditRequest(chatId, 80000, 36)
        CR->>CR: chatId → identité vérifiée, mêmes règles de validation
        CR-->>B: {reference, PENDING}
        B->>T: « Demande enregistrée, référence CR-… »
    else annulation, expiration ou conversation abandonnée
        B->>B: brouillon supprimé — aucune demande créée
    end
```

## Rôle de Keycloak

| Élément | Rôle |
|---|---|
| Client `ebank-angular` (public, PKCE) | Connexion OpenID Connect des utilisateurs Angular |
| Client `ebank-bot` (confidentiel, service account) | Le chatbot obtient un jeton `client_credentials` avec le rôle `BOT` pour appeler les outils MCP |
| Rôle `CLIENT` | Déposer une demande, voir **ses** demandes, associer Telegram |
| Rôle `CONSEILLER` | Voir et traiter toutes les demandes, tableaux de bord |
| Rôle `BOT` | Seul autorisé sur l'endpoint `/mcp` du service crédit |

Chaque microservice est un *resource server* OAuth 2.0 (Spring Security) : il vérifie la signature du JWT
avec les clés publiques de Keycloak et applique les droits **côté serveur**. L'API Gateway relaie l'en-tête
`Authorization` sans le modifier.

## Pourquoi le LLM ne peut ni usurper une identité ni créer une demande seul

- Le `chatId` envoyé aux outils MCP vient de l'update Telegram traitée par notre code (via le `ToolContext`
  de Spring AI), jamais d'un paramètre choisi par le modèle.
- Le LLM n'a pas d'outil « enregistrer » : il ne peut que préparer un brouillon. L'appel MCP
  `submitCreditRequest` est fait par le code du bot **uniquement** au clic sur « Confirmer », pour le brouillon
  affiché (identifiant unique, expiration 10 min).
- Les outils MCP du service crédit ne sont pas exposés au LLM ; le service crédit refuse tout appel MCP sans
  jeton `BOT`.
