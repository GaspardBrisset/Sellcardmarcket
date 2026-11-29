# PokéScan

App Android perso : on montre une carte Pokémon à la caméra, l'app lit son numéro (ex. `025/165`), trouve la carte (TCGdex, en français) et affiche son prix Cardmarket en euros pour une carte brute. Un appui l'ajoute à la liste « À vendre ».

- Scanner : caméra + reconnaissance de texte ML Kit (hors ligne), lampe, recherche manuelle par nom ou numéro
- Fiche : prix conseillé (tendance Cardmarket), moyennes 7 et 30 jours, plus bas ; variantes Normale / Reverse / Holo
- À vendre : état (MT…PO), quantité, mon prix, actualisation des prix, export CSV, lien Cardmarket

Chaque push sur `main` compile l'APK et prend des captures dans un émulateur (onglet Actions → artefacts `apk` et `captures`).
