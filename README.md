# JobMarketAnalyzer (JMA)
Application Java (POO / MVC) de collecte (Web Scraping), extraction NLP, classification ML et analyse statistique du marché de l'emploi.

## Architecture
- `users` : Gestion des acteurs (`User`, `JobSeeker`, `Administrator`)
- `model` : Entités métier (`JobOffer`, `Skill`)
- `collector` : Scrapers multi-portails (`DataCollector`, `RekruteScraper`, `EmploiMaScraper`, `AnapecScraper`)
- `nlp` & `ml` : Nettoyage, extraction de compétences et classification automatique
- `services` : Pipeline d'analyse et statistiques du marché
- `dao` & `exceptions` : Persistance JDBC MySQL et gestion des erreurs
- `ui` : Interface graphique utilisateur
