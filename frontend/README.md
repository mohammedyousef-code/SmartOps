# SmartOps — Frontend

React 18 + TypeScript + Vite + Tailwind CSS + React Router + TanStack Query + Axios + Recharts.

## Développement
```bash
npm install
cp .env.example .env      # VITE_API_URL = URL de l'API Gateway (http://localhost:8080)
npm run dev               # http://localhost:5173
npm test                  # tests unitaires (Vitest + Testing Library)
npm run build             # vérification TypeScript + build de production
```

## Rôles et pages
| Rôle | Pages |
|---|---|
| Admin | tableau de bord, utilisateurs, départements, techniciens, tickets, assignation, SLA & catégories, rapports (export CSV), audit |
| Employé | tableau de bord, nouveau ticket (avec pièces jointes), mes tickets, détail + conversation |
| Technicien | tableau de bord, tickets assignés, interventions, rapports, recommandations IA, documentation |
| Manager | analytique, départements, techniciens (charge), rapport SLA |
| Tous | notifications, profil, détail d'un ticket |

## Sécurité
- Access token JWT conservé en mémoire ; refresh token dans `sessionStorage` (effacé à la fermeture de l'onglet).
- Renouvellement automatique sur 401 (un seul refresh même si plusieurs requêtes échouent en parallèle).
- Les règles d'accès réelles sont appliquées par les services ; l'interface masque seulement les actions impossibles.
