# Kösem Sultan – Minecraft-Mod (Fabric 1.21.1)

Kösem Sultan als Begleiterin: Sie folgt dir mit ihrem Stab, redet per **Simple Voice Chat** mit dir
und – wenn du in einer Voice-Chat-Gruppe bist – mit allen Leuten in der Gruppe. Sie versteht und spricht
**Deutsch und Türkisch** (sie antwortet in der Sprache, in der man sie anspricht).

## Was sie kann
- **Siegel der Kösem Sultan** (Kreativ-Tab „Werkzeuge“) rechtsklicken → sie erscheint und gehört dir
- Sie **folgt dir** gemächlich, öffnet Türen, kommt nach, wenn du zu weit weg bist
- **Rechtsklick** auf sie → sie spricht dich an
- **Schleichen + Rechtsklick** → sie wartet / folgt wieder
- **Sprechen** (Voice Chat): Du redest einfach, sie antwortet mit Stimme. Andere Spieler müssen „Kösem“, „Sultan“ oder „Valide“ sagen
- **Sprachbefehle**: „warte“ / „bekle“ → bleibt stehen, „folge mir“ / „gel“ → kommt mit
- **Gruppe**: Bist du in einer Voice-Chat-Gruppe, hört sie alle in der Gruppe und spricht in die Gruppe
- **Chat**: „Kösem, wo finde ich Diamanten?“ geht auch per Text
- Sie kennt die Lage (Tageszeit, Wetter, Biom, deine Lebenspunkte) und reagiert darauf

## Was du brauchst
Auf **Server und allen Clients**:
1. Fabric Loader für 1.21.1
2. Fabric API
3. Simple Voice Chat (Fabric, 1.21.1)
4. diese Mod (`koesem-sultan-1.4.0.jar`, unter *Releases* oder *Actions → Artifacts*)

Und einen **kostenlosen Gemini-Schlüssel**: aistudio.google.com/apikey → „Create API key“ (keine Kreditkarte).
Optional zusätzlich einen kostenlosen **Groq**-Schlüssel (console.groq.com/keys) für schnellere Antworten und mehr Gespräche pro Tag.
Die Schlüssel stehen **nur in deiner lokalen Config** (`config/koesem_sultan.json`), nie im Code – Mitspieler sehen sie nicht.
**Lade diese Datei niemals auf GitHub hoch** (sie steht deshalb in der `.gitignore`). Ist das Tageslimit der Stimme erreicht, antwortet sie im Chat.

## Gratis oder Premium
**Gratis (Standard):** Gemini- und/oder Groq-Schlüssel, kostet nichts. Kurze Antworten, Gedächtnis 14 Nachrichten.

**Premium (kostenpflichtig, optional):** Kösem läuft komplett über OpenAI mit den besten Modellen:
- klügere Antworten (`gpt-4.1`) mit echten Tipps zu Bauen, Kampf, Redstone, bis zu 4 Sätze
- besseres Zuhören (`gpt-4o-transcribe`), versteht dich auch bei Lärm und Akzent
- natürlichere Stimme (`gpt-4o-mini-tts`)
- merkt sich 60 statt 14 Nachrichten und greift alte Themen von selbst auf
- lebendigere Persönlichkeit (Launen, Humor, Stolz)

So schaltest du es ein:
1. Auf platform.openai.com Guthaben aufladen (z. B. 5 $) und einen API-Schlüssel erstellen
2. In `config/koesem_sultan.json` bei `openaiApiKey` eintragen
3. Im Spiel `/koesem premium an` (Server) bzw. `/kosem premium an` (Client-Modus)

Ist das Guthaben leer, wechselt sie automatisch zurück auf Gratis (`premiumFallbackToFree`).
`/koesem premium` zeigt an, in welchem Modus sie gerade läuft.

## Einrichten
1. Server einmal mit der Mod starten → es entsteht `config/koesem_sultan.json`
2. Dort bei `geminiApiKey` deinen Schlüssel eintragen (optional `groqApiKey`)
3. Im Spiel `/koesem reload` (oder Server neu starten)

Wichtige Einstellungen in der Config:
| Feld | Bedeutung |
|---|---|
| `voice` | Stimme (Standard `sage`). Andere: `alloy`, `ash`, `ballad`, `coral`, `shimmer` … |
| `voiceStyle` | Wie sie klingen soll (ältere, würdevolle Königinmutter) |
| `chatModel` | KI-Modell für Antworten (`gpt-4.1-mini` = schnell und gut) |
| `hearingRange` | Wie weit sie dich ohne Gruppe hört (Blöcke) |
| `othersMustSayName` | Fremde müssen ihren Namen sagen |
| `ownerMustSayName` | Auch du musst ihren Namen sagen (falls sie zu viel antwortet) |

Falls OpenAI ein Modell umbenennt: einfach den Namen in der Config ändern.

## Befehle
- `/koesem rufen` – holt sie zu dir (auch aus dem Nether/End)
- `/koesem warten` – warten / folgen umschalten
- `/koesem reload` – Config neu laden (OP)
- `/koesem premium [an|aus]` – Premium anzeigen / umschalten (OP)

## Die .jar bauen
**Ohne etwas zu installieren (empfohlen):**
1. Reiter **Actions** → „Mod bauen“ läuft bei jedem Push automatisch
2. Wenn fertig: unten bei *Artifacts* `koesem-sultan-mod` herunterladen → darin liegt die .jar

**Lokal:** Java 21 + Gradle 8.12 installieren, im Ordner `gradle build` ausführen → `build/libs/`.

## Anpassen
- Charakter / Sprechweise: `src/main/java/com/koesemsultan/ai/Persona.java`
- Aussehen: `src/main/resources/assets/koesem_sultan/textures/entity/koesem_sultan.png` (normaler 64×64-Skin, schlanke Arme)

## Client-Modus (auf fremden Servern mit Simple Voice Chat)
Wenn der Server die Mod **nicht** hat, kannst du sie trotzdem nutzen:
- `/kosem rufen` – Kösem erscheint **nur bei dir** und folgt dir
- `/kosem warten` – warten / folgen
- `/kosem sag <Text>` – ihr etwas schreiben (bleibt privat)
- `/kosem weg` – sie verschwindet
- `/kosem premium [an|aus]` – Premium anzeigen / umschalten

Sie hört dich und die Leute in deiner Voice-Chat-Gruppe. Ihre Stimme wird in **dein Mikrofon gemischt** –
die anderen hören sie also über dich. Kopfhörer benutzen, sonst hört sie sich selbst über deine Lautsprecher.
Die Schlüssel (Gemini/Groq) stehen dann in **deiner** config/koesem_sultan.json.
Achtung: Manche Server verbieten solche Mods – Regeln vorher prüfen.

## Mitmachen
Fehler gefunden oder Idee? Gerne ein **Issue** oder einen **Pull Request** aufmachen – siehe [CONTRIBUTING.md](CONTRIBUTING.md).

## Lizenz
[MIT](LICENSE) © 2026 Mert Özkemik

*Fan-Projekt. Kösem Sultan ist eine historische Person; die Mod verwendet keine Inhalte aus Fernsehserien.
Nicht verbunden mit Mojang oder Microsoft.*
