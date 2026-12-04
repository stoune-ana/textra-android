# TEXTRA — extraire le texte de n'importe quelle image

Application Android 100 % hors ligne (aucune permission Internet).

- Ouvrir une image : galerie, appareil photo, fichier (image ou **PDF**), ou « Partager → TEXTRA » / « Ouvrir avec » depuis une autre appli.
- **Onglet Image** : toucher un mot pour le prendre, double-appui = la ligne, appui long puis glisser = un passage. « Tout », « Aucun », « Garder seulement ».
- **Onglet Texte** : tout le texte, modifiable ; liens, e-mails et numéros détectés (un appui pour ouvrir / appeler) ; lecture à voix haute.
- **Langues** : Auto, Français · Anglais (ML Kit, intégré), Arabe · Mixte (Tesseract, arabe + français + anglais).
- **Exports** (enregistrer ou partager) : PDF, PDF image + texte, Word (.docx), Excel (.xlsx, une case par colonne, nombres calculables), .txt, envoi vers Notes.
- Historique local, rotation de l'image, PDF multipage (« Lire toutes les pages »).

## Compilation
GitHub Actions (`.github/workflows/build.yml`) : télécharge les données Tesseract, lance les tests, compile `TEXTRA.apk`
(artefact + release `textra-latest`).

Polices : Inter (SIL OFL, voir FONTS-OFL.txt). Données OCR : tesseract-ocr/tessdata (Apache 2.0).
