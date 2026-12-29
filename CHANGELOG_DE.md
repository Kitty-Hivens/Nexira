# Änderungen

Was jede Nexira-Version für die Person bedeutet, die den Launcher benutzt.
Gepflegt ab Version 2.3.4-beta4, das englische Original steht in
[CHANGELOG_EN.md](./CHANGELOG_EN.md).

Das Entwicklungsprotokoll ist ein eigenes Dokument:
[CHANGELOG.md](./CHANGELOG.md). Es nennt Klassen und Mechanismen und muss
nicht gelesen werden, um eine Version zu verstehen.

## [2.6.0] - 2026-12-29

**Öffnet „Installieren und neustarten“ wieder die alte Version, schließe den Launcher und starte ihn wie gewohnt.** 2.6.0 ist dann schon installiert, und der Knopf selbst ist ab dieser Version repariert.

Ein großes Update. Die Startseite und die Seite eines Packs sind neu gemacht, die Bibliothek ist auf die Startseite umgezogen, Konten öffnen sich in einer Karte neben der linken Leiste, der Videoplayer ist neu, du kannst dich mit Microsoft anmelden und mit deiner eigenen Lizenz spielen, ein Klick auf einen Server startet das Spiel direkt dort, und auf SmartyCraft-Server kommst du jetzt auch mit Minecraft 1.21.11 und neuer, 26.3 eingeschlossen. Manches Gewohnte liegt jetzt an einer anderen Stelle, deshalb steht das zuerst.

### Was wohin umgezogen ist

- Die Bibliothek ist keine eigene Seite mehr. Alle Packs stehen unten auf der Startseite unter „Alle Packs“, mit Suche, Filtern und Sortierung. Die erste Kachel erstellt ein Pack, importiert eines aus einer Datei oder öffnet den Katalog.
- Statt „Profil“ steht in der linken Leiste das Gesicht deines Spielers. Ein Klick öffnet eine Karte mit Anmelden, Abmelden, deinen anderen Konten und dem SmartyCraft-Guthaben.
- „Anzeigen als“ gibt es nicht mehr. Klicke in der Karte auf ein Konto, um es zum Hauptkonto zu machen. Ein Stern markiert das Konto, mit dem Packs dieses Dienstes starten.
- Skins werden im „Kleiderschrank“ hochgeladen.
- Die Einstellungen sind jetzt unten in der linken Leiste, neben der Konsole.
- Die Startseite und die Seite eines Packs haben keine rechte Leiste mehr. Ihre Neuigkeiten stehen auf der Startseite, und auf den übrigen Seiten ist die Leiste noch da.
- Das alte Aussehen der Pack-Seite gibt es weiterhin. Du schaltest es in den Einstellungen ein: „Erscheinungsbild“, „Stil der Pack-Seite“, „Karte“.
- Ressourcenpakete und Shader werden jetzt nur noch im Spiel selbst eingeschaltet, der Launcher hat dafür keinen Schalter. Ein Paket, das du im Launcher ausgeschaltet hattest, bekommt seinen normalen Namen zurück, wird im Spiel aber nicht von selbst aktiv. Mods behalten ihren Schalter.

### Wenn du die Oberfläche umgestellt hast

- Deine Anordnung bleibt, wie sie ist. Deshalb fehlen darin die neue Startseite und die Kontokarte, und die Seite der Bibliothek ist weg. Um die Liste der Packs zurückzuholen, öffne den Editor (Strg+E) und setze das Widget „Alle Packs“ auf die Startseite. Der andere Weg ist die Rückkehr zur Standardoberfläche, die deine eigene Anordnung löscht. Das gilt auch für früher gespeicherte Presets.
- Vor deiner ersten Änderung im Editor wird die bisherige Oberfläche als Preset „Vor den letzten Änderungen“ gespeichert.
- 2.5.2 kann eine in dieser Version gespeicherte Anordnung nicht lesen und zeigt stattdessen die Standardoberfläche.
- Der Auswahlstil der linken Leiste ist wieder eine Kapsel, wenn du ihn in 2.5.0 oder früher gewählt und seitdem nicht geändert hast.
- Module aus einer jar-Datei müssen für diese Version neu gebaut werden, alte werden nicht geladen. Einstellungen von Effekten, die ein solches Modul mitgebracht hat, musst du neu setzen.

### Die Startseite

- Oben stehen die zuletzt gespielten Packs. Das ausgewählte ist groß zu sehen, darunter der Startknopf, die Seite, der Ordner, die Spielzeit und die Versionen. Das Regal lässt sich mit der Maus ziehen.
- Darunter folgen die Welten und Server dieses Packs, wartende Updates, Neuigkeiten und alle deine Packs.
- Die Neuigkeiten zeigen neue Versionen deiner Packs, Minecraft-Versionen und -Nachrichten sowie Neues von SmartyCraft, in einer Reihe nach Datum.

### Die Seite eines Packs

- Das Banner nimmt die ganze Breite ein, darunter stehen ein großer Startknopf und die Angaben zum Pack. Beim Scrollen klappt der Kopf zusammen, und die Liste bekommt fast das ganze Fenster.
- Auf dem Tab „Welten“ zeigt ein Server, wie viele Leute spielen, wie hoch die Latenz ist und wer gerade dort ist, sofern der Server es mitteilt.
- Eine Welt mit beschädigter Datei wird aus der Kopie gelesen, die das Spiel aufbewahrt. Ist auch die nicht lesbar, bleibt die Welt mit einem Hinweis in der Liste. Bisher verschwand sie wortlos.
- Die Logs haben ein eigenes Blatt, jede Stufe zeigt ihre Zeilenzahl, und ein Knopf bringt dich zurück zu den neuesten Zeilen.
- Auch die Einstellungen eines Modrinth-Packs zeigen die installierte Version, ihren Kanal und die neueste Version.
- Ein Pack ohne Bild hat im Katalog, auf der Startseite und auf seiner eigenen Seite dieselben Farben. Bisher änderten sie sich mit der Installation.
- „Projekte finden“ auf dem Tab „Inhalt“ öffnet den Katalog bei dem, was du gerade angesehen hast: Mods, Ressourcenpakete oder Shader.

### Anmelden und Starten

- Du kannst dich mit Microsoft anmelden. Packs von Modrinth und deine eigenen starten mit deiner Minecraft-Lizenz. Du gibst einen Code auf der Seite von Microsoft ein, dein Passwort erreicht den Launcher also nie. Für Microsoft sieht es so aus, als melde sich der Launcher von Minecraft selbst an.
- Ein Klick auf einen Server oder eine Welt eines Packs, auf seiner Seite oder auf der Startseite, startet das Spiel direkt dort. Für eine Welt braucht es Minecraft 1.20 oder neuer.
- Ein Pack kann immer auf denselben Server gehen: Wähle ihn in den Einstellungen des Packs auf dem Tab „Start“. Offline öffnet sich das Spiel im Menü.
- Auf SmartyCraft-Server kommst du mit Minecraft 1.21.11 und neuer, 26.3 eingeschlossen. Bisher schickte das Spiel den Beitritt an Mojang, und der Server wies ihn ab.
- SmartyCraft-Skins, die das Spiel selbst lädt, sind wieder zu sehen.
- Ein Pack für einen SmartyCraft-Server ohne Mods startet angemeldet. Bisher galt es jedes Mal als ungeprüft.
- Nach dem Zwei-Faktor-Code wird einmal gefragt, und der Start wartet darauf. Kam ein Code zu spät, kannst du einen neuen eingeben. Einen Start, der bei der Anmeldung wartet, brichst du mit dem Knopf des Packs ab.
- Ein Konto mit Zwei-Faktor-Authentifizierung startet ein Pack ohne Netz offline. Bisher tat der Startknopf nichts.
- Der Launcher nutzt eine SmartyCraft-Sitzung weiter, solange sie gültig ist, und meldet sich nicht bei jedem Start neu an. Der Zwei-Faktor-Code ist nicht mehr jedes Mal nötig, und ein Launcher, der neben einem laufenden Spiel geöffnet wird, beendet dessen Sitzung nicht.
- Ein Pack, das eine Lizenz braucht, startet mit einer frischen Microsoft-Sitzung. Bisher lehnten die Dienste des Spiels sie nach einem Tag ohne neue Anmeldung ab.
- Ohne Netz startet ein solches Pack unter deiner eigenen UUID, die Statistiken und Fortschritte in deinen Welten bleiben also deine.
- Ohne Netz bleibt der Launcher im gespeicherten SmartyCraft-Konto angemeldet. Bisher meldete er sich ab und verlangte zum Spielen eine Anmeldung, die ebenfalls Netz braucht.
- Wird das Hauptkonto beim Start abgelehnt, etwa nach einer Passwortänderung, macht der Launcher mit deinem nächsten gespeicherten Konto weiter. Bisher meldete er sich ganz ab, und jedes Pack verlangte eine Anmeldung.
- Die Anmeldung ohne „Passwort speichern“ funktioniert auch neben einem gespeicherten Konto. Bisher schloss sich das Formular, und im Launcher blieb das alte Konto.
- Der Grund für eine abgelehnte Anmeldung steht in der Sprache der Oberfläche: falsches Passwort, nicht aktiviertes Konto, keine Verbindung und andere. Ließ sich eine Sitzung nicht erneuern, sagt die Benachrichtigung, dass das Spiel offline startet.
- Ein ohne „Passwort speichern“ angemeldetes Konto bleibt nutzbar, solange seine Sitzung gültig ist.
- Ist niemand angemeldet, nennt der Startknopf den Dienst, mit dem dieses Pack gespielt wird, und öffnet gleich dessen Formular. Bisher verlangte er nur eine Anmeldung, und man konnte sich beim falschen anmelden.
- Offline spielen kannst du nur mit einem Konto, in dem du schon einmal angemeldet warst, und zwar bei dem Dienst, den das Pack braucht. Bisher genügte im Offlinemodus jedes Konto.
- Ist eine Anmeldung abgelaufen, hat ihre Benachrichtigung den Knopf „Offline spielen“. Fehlt dem Launcher die Anmeldung, die ein Pack braucht, startet das Pack nicht, und der Grund wird genannt.
- Können Passwörter nur in einer Datei des Launchers gespeichert werden, sagt das Anmeldeformular es vor der Anmeldung.

### Video

- Videos von Seiten wie YouTube kommen in voller Qualität, standardmäßig 1080p, und du kannst die Qualität wählen. Von YouTube gab es bisher nur 360p. Dafür muss ffmpeg auf deinem Computer installiert sein, ohne ffmpeg bleibt es bei 360p.
- Der Player ist neu: Titel und Autor, ein Bild über der Zeitleiste, Geschwindigkeit, Wiederholung und der Wechsel von einem Video der Galerie zum nächsten. Im Vollbild füllt jetzt das Fenster selbst den Bildschirm.
- Ein Video in der Galerie eines Packs läuft an seinem Platz und nicht über dem Fenster.
- Videos belasten den Prozessor weniger, wenn die Grafikkarte sie dekodiert, und eines, mit dem die Karte nicht zurechtkommt, läuft ohne sie weiter. Manche Dateien beendeten den Launcher auf Intel-Grafik.
- Ein Versuch, standardmäßig aus: Die Grafikkarte kann ein Video aus seinen ursprünglichen Daten zeichnen. Ein 4K-Video mit 60 Bildern pro Sekunde läuft so flüssig und braucht weniger Speicher. Du schaltest es in den Einstellungen unter „Video“ ein oder hinter den drei Punkten des Players. Auf manchen Grafikkarten bleibt der Platz des Videos leer, dann schalte es aus.

### Klänge und Musik

- Die Oberfläche hat Klänge. Sie sind standardmäßig aus. Du schaltest sie in den Einstellungen ein: „Erscheinungsbild“, „Oberflächenklänge“. Dort ist auch ihre Lautstärke. Während ein Spiel läuft, schweigen sie.
- Ein Titel in Ogg, ob Opus, Vorbis oder FLAC, wird mit Namen und Interpret angezeigt. Bisher stand dort der Dateiname.
- Ein Video in deiner Musik hat ein Cover: ein Bild daraus, wenn die Datei selbst keines enthält.
- Die Musik pausiert, wenn deine Kopfhörer getrennt werden.
- „Nächster Titel“ spielt nach einer Datei, die sich nicht öffnen ließ, sofort weiter und wartet nicht auf einen Klick.
- Der Wiederholmodus bleibt nach einem Neustart erhalten.
- Antwortet der Ton des Systems langsam, friert das Fenster beim Klick auf Wiedergabe nicht mehr ein.
- Unter Linux beginnt ein Titel, ein Video oder ein Hintergrundbild mit der Lautstärke seines eigenen Reglers. Bisher begann es mitunter mit der Lautstärke dessen, was davor lief, oder mit voller.
- Unter Windows haben Musik, Videos und Hintergrundbilder jeweils ihre eigene Lautstärke. Bisher änderte ein Regler die Lautstärke von allem, was der Launcher abspielte.
- Ein Video-Hintergrundbild, das der Launcher für deinen Bildschirm verkleinert hat, hat seinen Ton. Bisher war die kleinere Kopie stumm.
- Der Musikplayer öffnet auch Videodateien und spielt ihren Ton.
- Ein mit dem Player verbundenes Video-Hintergrundbild hat ein Cover: das aus der Datei oder ein Bild aus dem Video. Der Pfad der Datei ist für andere Programme nicht mehr sichtbar.

### Updates des Launchers

- Ab dem nächsten Update werden nur die geänderten Dateien geladen. Von 2.5.1 auf 2.5.2 waren es 34 MB für 1,2 MB an Änderungen. Die Java-Laufzeit kommt weiterhin ganz, wenn sie sich ändert.
- Der Neustart-Knopf nach einem Update öffnet die neue Version. Bei manchen AppImages öffnete er immer wieder die einst heruntergeladene, und nur ein gewöhnlicher Start half.
- Eine Version, die nicht gestartet ist, wird einmal mit dem Grund gemeldet und hat den Knopf „Noch einmal versuchen“. Bisher galt sie bei jedem Start als bereit.
- Updates starten unter Windows. Seit 2.5.0 konnte dort eine neue Version am Start scheitern oder auf einem langsamen Computer zu lange brauchen, und der Launcher kehrte zur alten zurück.
- Gibt es von einer neuen Version keinen Build für deinen Computer, steht das auf der Seite „Über den Launcher“. Bisher hieß es dort, du seist auf dem neuesten Stand.

### Dateien und Einstellungen von Packs

- Ein Update eines Packs löscht deine `options.txt` mit Tasten und Grafikeinstellungen nicht mehr, und eine Reparatur lässt sie in Ruhe. Auch deine Auswahl der Ressourcenpakete bleibt, bis eine neue Version des Packs andere auswählt. Ändert eine Version eines Modrinth-Packs die `options.txt` selbst, kommen die übrigen Zeilen aus ihr.
- Update und Reparatur eines Packs lassen deine Welten und deine Serverliste in Ruhe. Ein Update von Modrinth konnte `servers.dat` ersetzen und eine Welt löschen, die das Pack nicht mehr mitliefert.
- Eine Reparatur behält deine Fassung einer geänderten Datei neben der des Packs, mit der Endung `.old`, und ein Klick auf „Spielen“ setzt Konfigurationen nicht mehr zurück.
- Bringt eine neue Version eines Packs vom Spiegel eine Datei mit, die du schon hattest, bleibt deine, und die des Packs liegt daneben, mit der Endung `.new`. Bisher wurde deine überschrieben.
- Eine Datei, bei deren Namen eine neue Version des Packs nur Groß- und Kleinschreibung ändert, verschwindet unter Windows und macOS nach dem Update nicht mehr.
- Eine Mod von CurseForge, deren Download abgebrochen ist, wird zu Ende geladen. Ihretwegen ließ sich ein Pack bisher weder installieren noch aktualisieren.
- Ein großes Pack, das nach langer Spielzeit exportiert wurde, wird vollständig importiert. Bisher wurde ein Archiv mit mehr als 50.000 Dateien ganz am Ende abgelehnt. Eine beschädigte Datei wird als beschädigt benannt, und ein importiertes Pack hat ein Cover, wenn das Archiv eines enthält.
- Packs mit Forge 1.12.2, in denen eine Mod ihre eigene Bibliothek entpackt, zum Beispiel RPG, werden nicht mehr als verändert geschlossen.
- NeoForge-Packs mit Minecraft 1.20.5 und neuer führen keine Abhängigkeiten mehr auf, die eine Mod nur unter Forge braucht.
- Ein Wiederherstellungspunkt fragt nach und sagt, was verloren geht. Bisher wurde das Pack sofort zurückgesetzt.
- Die Rückkehr zu einem Wiederherstellungspunkt lässt Welten, wie sie sind, und legt selbst einen Punkt an, lässt sich also rückgängig machen. Bisher fiel eine mitgelieferte Welt auf den Tag des Updates zurück.
- Ein Wiederherstellungspunkt bewahrt Einstellungen und Konfigurationen so, wie sie waren. Bisher veränderte das Spiel auch den Punkt selbst.
- Ressourcenpakete und Shader lassen sich aus dem Katalog installieren, während das Spiel läuft.
- Eine Mod für das Pack, das du gerade spielst, ist schon vor dem Klick mit „Nach dem Spiel“ markiert. Sie lässt sich installieren, sobald das Spiel geschlossen ist.
- Ein Pack, das unter einer Version für mehrere Loader erscheint, wird auf den Build für deinen Loader aktualisiert. Bisher wurde der zuletzt erschienene angeboten, auch für einen anderen.
- Ein Update eines Modrinth-Packs springt nicht mehr von einer fertigen Version auf eine Alpha oder Beta. Bisher wurde die neueste Version angeboten, egal welche.
- Auf der Versionsseite kannst du zur selben Version eines Packs für einen anderen Loader wechseln. Vorher stehen dort die Mods, die du selbst hinzugefügt hast: Sie bleiben und funktionieren dann vielleicht nicht.
- Ein Pack von Modrinth heißt wie sein Projekt. Bisher kam der Name aus dem Archiv, und in der Bibliothek konnte ein Pack 26.3-NeoForge heißen.
- Ein neues Pack für ein Projekt aus dem Katalog kann jeden Loader nutzen, den der Launcher hat, auch Legacy Fabric.
- Einstellungen, Notizen und die Liste der Module, die sich nicht lesen lassen, bleiben unter anderem Namen neben den neuen liegen und gehen nicht verloren.
- Der Datenordner lässt sich nicht verschieben, während ein Spiel läuft.
- Das erste Update eines Packs nach dem Umstieg von einem älteren Launcher behält deine Auswahl der Ressourcenpakete.
- Ein Spiel, das nach dem Schließen des Launchers weiterlief, wird beim nächsten Start gefunden: Du kannst es beenden, und seine Zeit wird gezählt. Bisher ließ sich ein zweites in denselben Ordner starten.
- Auch eine Spielzeit unter einer Stunde wird angezeigt.
- Vor dem Aktualisieren von Mods siehst du die ganze Liste: welche Dateien und von welcher Version auf welche.
- Ressourcenpakete und Shader aus dem Katalog heißen nach dem Projekt und nicht nach der Datei.
- Ressourcenpakete und Shader, die mit einem Pack kommen, tragen den Namen, den sein Autor ihnen gegeben hat, mit Beschreibung und Symbol, wenn es sie gibt.
- Hältst du eine Zeile auf dem Tab „Inhalt“ gedrückt, wird genau diese ausgewählt. Bisher wählte ein Druck auf ihre obere Hälfte die Zeile darüber.
- Der Ordner eines neuen Packs behält die Buchstaben seines Namens, auch Umlaute.

### Java und alte Versionen des Spiels

- Minecraft 1.7 bis 1.18.1 startet mit Schutz vor Log4Shell (CVE-2021-44228), der Lücke, durch die eine Chatnachricht fremden Code ausführen konnte.
- Minecraft 1.17 und 1.17.1 starten.
- Minecraft 1.13 bis 1.18.2 startet auf Computern mit ARM-Prozessor: auf Macs, unter Linux und Windows. Bisher lehnte der Launcher das dort ab.
- Ein Pack mit ZGC auf Java 17 startet. Argumente, die das gewählte Java nicht kennt, werden weggelassen, und die Konsole nennt sie.
- Ein Pack vom Spiegel läuft auf dem Java, das sein Autor angegeben hat, und lwjgl3ify auf dem, für das seine Version gemacht ist.
- Hat der Autor eines Packs ein Java angegeben, auf dem diese Version des Spiels nicht läuft, wird ein passendes genommen.
- Der automatische Arbeitsspeicher eines Packs sinkt nach einer kurzen ersten Sitzung nicht mehr.
- Der automatische Arbeitsspeicher beginnt bei höchstens 6 GB und wächst bis 8, und die Einstellungen eines Packs zeigen den Wert, mit dem es das nächste Mal startet.
- JVM-Argumente lassen sich von Hand eingeben. Was du eintippst, geht vor und bleibt, wenn du das Preset wechselst.
- Minecraft vor 1.6 startet, bis zurück zu den Betas, und mit Ton. Bisher beendete es sich sofort.
- Minecraft 1.6 bis 1.7.2 hat seine Klänge und Sprachen.
- Forge lässt sich für Minecraft 1.6.1 bis 1.12.2 installieren. Bisher gingen nur seine letzten Builds für 1.12.2. LiteLoader, Cleanroom und lwjgl3ify werden nur für die Versionen angeboten, auf denen sie laufen.
- Ein Pack ohne eigene JVM-Argumente startet ab Minecraft 26.1 mit denen, die Mojang für seine Version empfiehlt. Der Arbeitsspeicher bleibt so, wie der Launcher ihn setzt.

### Das Fenster

- Verweigert die Grafikkarte das Fenster, zeichnet der Launcher es mit dem Prozessor. Bisher schloss er sich ganz ohne Fenster.
- Die Größe der Oberfläche lässt sich in den Einstellungen unter „Erscheinungsbild“ ändern, von 80 bis 150 Prozent.
- Unter Windows mit vergrößerter Anzeige, etwa 150 Prozent, wird das Fenster nicht mehr mit jedem Start kleiner.
- Seiten öffnen sich schneller, und mit einem HD-Skin friert das Fenster beim Öffnen von Kleiderschrank oder Profil nicht mehr ein.
- Der Wechsel von der Startseite in den Katalog stockt nicht mehr. Bisher ordnete der Launcher in diesem Moment die Seite neu an, die du gerade verlässt.
- Die Liste auf dem Tab „Inhalt“ bleibt nach dem Scrollen auf einer ganzen Zeile stehen.
- Der Wiederherstellungsmodus zeigt seinen Bildschirm wieder. Wer die Anordnung nicht geändert hatte, sah ein leeres Fenster.
- Ein Klick neben die Einstellungen schließt sie, ein Klick neben die rechte Leiste schließt sie dort, wo sie über die Seite gleitet, und ein Klick auf die Titelleiste schließt ein offenes Menü.
- Im Vollbild gibt es keine Fensterknöpfe.
- Nach dem Schließen der Einstellungen bleibst du auf der Seite, von der aus du sie geöffnet hast.
- Ein Bild in einer Beschreibung steht dort, wo sein Autor es hingesetzt hat, in der Mitte oder rechts.
- Das Menü eines Textfelds ist in der Sprache der Oberfläche, und nicht verfügbare Einträge lassen sich nicht anklicken.
- Die Konsole setzt keine eigenen Zeiten vor die Zeilen, denn das Spiel schreibt sie selbst. Du schaltest sie in den Einstellungen wieder ein: „Konsole“, „Zeitstempel“.
- Knöpfe an Benachrichtigungen und Neuigkeiten in der rechten Leiste reagieren auch dann, wenn die Maus sich etwas bewegt.
- Eine Installation, ein Import oder ein Update nach einem Fehlschlag ist sofort zu sehen. Bisher versteckte sich so etwas dahinter als „+1“.
- Die letzte Zeile einer langen Liste lässt sich über die Anzeige einer laufenden Installation hinaus scrollen. Bisher verdeckte die Anzeige sie.
- Bei Fragen zu etwas, das sich nicht rückgängig machen lässt, ist die Aktion jetzt ein eigener Knopf und der Ausweg einfacher Text. Bisher unterschied sie nur die Farbe.
- Unter NixOS funktionieren Tray, Benachrichtigungen, die Mediensteuerung des Desktops, die Tonausgabe und der Passwortspeicher des Systems.
- Unter Windows kommt eine Benachrichtigung, wenn der Launcher abstürzt.
- Die Feder des Launchers steht jetzt in der Titelleiste, in der Farbe des Designs, und im Tray, wo sie auf dunkler wie auf heller Leiste zu sehen ist.
- Ein Hintergrundbild, das sich nicht lesen lässt, hindert den Launcher nicht mehr am Öffnen. Ein hochkant aufgenommenes Foto oder Video vom Handy liegt als Hintergrund nicht mehr auf der Seite.
- Wird ein Hintergrundbild nicht angezeigt, steht der Grund unter dem Namen der Datei.

### Auf dem Handy

- Minecraft 26.3 läuft auch auf dem Handy. Ein Gamepad funktioniert darin noch nicht, und Links im Spiel öffnen sich nicht.
- Der erste Start ist in der Sprache des Handys und nicht auf Englisch.
- Der Stopp-Knopf wirkt auch, während das Spiel noch startet.
- Die Zurück-Geste öffnet das Menü des Spiels, wie Esc. Unter Android 16 schloss sie das Spiel.
- Videos von YouTube und anderen Videoseiten laufen auf dem Handy noch nicht, und Musik endet einige Zeit, nachdem der Launcher vom Bildschirm verschwunden ist. Beides ist geplant.
- Kopieren funktioniert. Die Knöpfe zum Öffnen von Ordnern sind weg, sie taten auf dem Handy nichts.
- Das Log eines Packs nimmt fast den ganzen Bildschirm ein, und seine Knöpfe brechen in eine zweite Zeile um.
- Bei einem Video-Hintergrundbild lässt sich die Lautstärke einstellen, und es lässt sich mit dem Player verbinden.
- Die Klänge der Oberfläche und der Benachrichtigungen sind auch auf dem Handy zu hören. Ist es stumm geschaltet, schweigen sie.

### Womit sich der Launcher jetzt verbindet

- Für die Minecraft-Nachrichten liest der Launcher zwei öffentliche Dateien von `launchercontent.mojang.com`. Bisher hat er diese Seite nicht aufgerufen. Die Anfrage sagt nichts über dich, aber wie jede Seite sieht sie deine IP-Adresse. Willst du das nicht, entferne im Editor das Widget mit den Neuigkeiten von der Startseite. Auf dem Handy gibt es keinen Editor, dort lässt es sich noch nicht entfernen.
- Für die Neuigkeiten deiner Packs werden ihre Quellen, der Spiegel oder Modrinth, nach den Versionen deiner zehn letzten Packs gefragt.
- Server auf dem Tab „Welten“ werden direkt gefragt, wie in der Serverliste des Spiels, ohne Konto und nur, solange ihre Kacheln zu sehen sind. Der Server sieht dabei deine IP-Adresse.
- Wird ein Pack vom Spiegel installiert oder aktualisiert, trägt die Anfrage ein zusätzliches Wort, `install` oder `update`, damit der Spiegel Downloads zählen kann. Es sagt nichts über dich oder den Launcher, und eine eigene Anfrage dafür gibt es nicht.
- Die Anmeldung mit Microsoft läuft über `login.live.com`, Xbox Live und die Dienste von Minecraft. Eine gespeicherte Anmeldung wird beim Start und vor einem Spiel erneuert.
- Teile einer Antwort des Anmeldedienstes, in denen ein Stück eines Tokens stehen konnte, gelangen nicht mehr ins Log. Aus dem Absturzbericht wird der Name deines Benutzerordners entfernt.
- Beim Start und vor einem Spiel fragt der Launcher die SmartyCraft-Brücke, ob die Sitzung noch gültig ist. Er hat die Brücke auch vorher angesprochen, sich aber jedes Mal neu angemeldet.

### Entfernt

- Die Frage nach einem nicht vertrauenswürdigen Zertifikat und der Abschnitt „Netzwerk“ der Einstellungen. Sie waren nur für die Website von SmartyCraft nötig, und die ruft der Launcher nicht mehr auf.
- Der Schalter „Visueller JVM-Argument-Builder“ in den Einstellungen. Er bewirkte nichts, und der Builder selbst ist weiterhin in den Einstellungen jedes Packs.
- Das „Auto-Archiv“ in diesem Builder. Kein Java hat eine solche Option, und mit ihr startete das Spiel womöglich nicht.
- Die Einstellung „Weniger Bewegung“. Sie änderte nichts Sichtbares.
- Der SmartyCraft-Abschnitt der Einstellungen mit seinen zwei Schaltern. Der Netzwerk-Agent, ohne den der Server dich nicht hineinlässt, ist jetzt immer an, und die Sitzung bewahrt der Launcher von selbst.

### Hilfe gesucht: Windows und eine Grafikkarte

- Das Dekodieren von Video auf der Grafikkarte wurde unter Windows bisher auf einem einzigen Computer ausprobiert. Hast du Windows, prüft [dieses kleine Programm](https://github.com/Kitty-Hivens/skinema/issues/133) deine Karte in etwa fünf Minuten. Es sendet selbst nichts, sondern legt `gpu-report.txt` neben sich ab: die Windows-Version, die Zahl der Prozessoren, die Grafikkarte, ihren Treiber und die Ergebnisse. Sieh dir die Datei an und hänge sie auf derselben Seite an, die alle sehen können. Dafür brauchst du ein GitHub-Konto, für den Download nicht. Windows warnt eventuell vor einem unbekannten Herausgeber, denn das Programm ist nicht signiert.

## [2.5.2] - 2026-12-21

Ein kleines Update mit Korrekturen.

- Die Konsole bekommt immer ihre Schrift für Braille-Zeichnungen. Ab und zu blieb sie bei einer einfachen Schrift.
- Wenn der SmartyCraft-Dienst des Projekts nicht erreichbar ist, holt der Launcher Skins und Umhänge nicht mehr von der SmartyCraft-Website. Bis der Dienst wieder antwortet, werden keine angezeigt.
- Der Schalter „Dunkles Design“ in den Einstellungen hat die Farbe des Designs, wie alle anderen Schalter.
- „Über den Launcher“: Die Angaben zu deinem Computer klappen gleichmäßig um das Zeichen in der Mitte auf, ein schmales Fenster verliert keinen Platz mehr an eine Kopieren-Schaltfläche, die dort nicht erscheint, und die Danksagungen an die Tester haben wieder ihre Überschrift.

## [2.5.1] - 2026-12-21

Ein kleines Update mit vier Korrekturen.

- Ein Rechtsklick auf ein Textfeld schließt den Launcher nicht mehr. Er öffnet das Menü mit Ausschneiden, Kopieren und Einfügen, im Fenster ebenso wie in Seitenleisten und Dialogen.
- Modpacks von SmartyCraft melden sich wieder mit deinem SmartyCraft-Konto an, wenn bei „Anzeigen als“ Auto gewählt ist. Bisher starteten sie offline.
- Die Versionsansicht eines Modpacks hat nur noch einen Rahmen und eine Schließen-Schaltfläche.
- Unter Wayland zeigt die Titelleiste nur die Schaltflächen, die deine Arbeitsumgebung unterstützt. Unter Hyprland und Sway tat die Schaltfläche zum Minimieren nichts, unter Sway auch die zum Maximieren, deshalb fehlen sie dort jetzt.

## [2.5.0] - 2026-12-19

2.5.0 ist eine große Version. Sie enthält 2.4.11, die nie für sich allein erschienen ist, und anderthalb Wochen Arbeit darüber hinaus: eine neue Info-Seite, Einstellungen, die sich über der aktuellen Seite öffnen, eine abgesicherte Verbindung zu SmartyCraft-Servern, einen Launcher, der unter macOS wieder startet, eine erste Beta für Windows und Linux auf ARM, und Forge und NeoForge, die sich auf dem Handy installieren lassen.

### Modpacks ohne Serverbindung brauchen eine Lizenz

Ein Modpack, das keinen Server nennt, ob von Modrinth, aus dem Katalog oder selbst erstellt, startet jetzt mit dem eigenen Microsoft-Konto, und ohne angemeldetes Konto startet der Launcher es nicht. Bisher startete es unter einem beliebigen Namen. Die Anmeldung über Microsoft ist selbst noch nicht offen: Microsoft hat den Launcher noch nicht für seine Spieledienste freigegeben, und bis dahin bricht die Anmeldung beim letzten Schritt ab. Modpacks von SmartyCraft sind nicht betroffen.

### Verbindung zu einem SmartyCraft-Server

Das Spiel verbindet sich jetzt über unseren Dienst und verschlüsselt. Bisher ging das Token des Kontos bei jedem Betreten eines Servers über einfaches http und war für jeden im selben Netz lesbar, weil die Spielbibliothek von SmartyCraft selbst es so festgeschrieben hatte.

### Erneut anmelden

Wer den Launcher seit Juli nicht gestartet hat, wird einmal erneut nach der Anmeldung gefragt. Der alte Speicher, aus dem die Konten im Juli umgezogen sind, ist entfernt. Modpacks, Einstellungen und Welten bleiben, wo sie sind.

### Die Info-Seite

Die Info-Seite ist jetzt ein einzelnes Blatt: die Feder, ein Motto, die Version, die Leute hinter dem Launcher und die, die ihn getestet haben, ein Dank an dich, und die Lizenzen von allem, was der Launcher mitbringt, jeweils mit dem, was sie erlauben und verlangen, und einem Link zum Quellcode genau der laufenden Version. Die Angaben zum Rechner liegen hinter einem kleinen Griff und lassen sich mit einem Druck kopieren, für einen Fehlerbericht. Der Update-Knopf dort sagt, wie es um das Update steht: bereit für einen Neustart oder eines, das installiert werden muss.

### Einstellungen über der Seite

Die Einstellungen und die Versionen eines Modpacks öffnen sich über der aktuellen Seite, und beim Schließen geht es dorthin zurück statt zur Startseite. Auf dem Handy nehmen sie den ganzen Bildschirm ein, um die Kameraaussparung herum, und Zurück geht erst einen Schritt zurück, bevor es schließt.

### Updates

- Wird der Launcher während des Starts nach einem Update mit Strg+C, durch ein geschlossenes Terminal oder eine Abmeldung beendet, wird das Update nicht mehr verworfen.
- Die Versionshinweise im Update-Dialog haben eine Bildlaufleiste.

### Spielzeit

Die Spielzeit wird beim Spielen geschrieben, alle halbe Minute, sodass ein abgestürzter Launcher oder ein ausgefallener Rechner eine halbe Minute verliert und nicht die ganze Sitzung. Ein Laptop, der mit offenem Spiel die Nacht verschlafen hat, zählt die Nacht nicht mehr als gespielt.

### Modpacks und Katalog

- Eine Modpack-Seite und eine Katalogkarte zeigen die neueste Version, sobald der Mirror sie hat. Bisher konnte bis zu einen Tag lang die vorige zu sehen sein.
- Ressourcenpakete und Shader zeigen einen Namen und eine Version, aus dem Dateinamen gelesen, wo das Paket selbst nichts dazu sagt.
- Eine fehlgeschlagene Installation sagt es in der Sprache der Oberfläche, und ihr Ring sieht nicht mehr aus wie ein fertiger Download in Rot. Eine beendete Installation bietet kein Abbrechen mehr an.
- Ein Loader, den das Gerät nicht installieren kann, wird mit Worten abgelehnt, in der eigenen Sprache.
- Die Widget-Palette, die Beschreibung eines Modpacks und die eines Projekts haben Bildlaufleisten. Jetzt sieht man, wie lang diese eine Beschreibung wirklich ist.

### Garderobe und Figur

- Der Umhang, den das Konto auf dem Server trägt, wird angezeigt und als getragen markiert, auch ein Clan-Umhang und auch einer, der außerhalb des Launchers gesetzt wurde.
- Die Figur zeichnet die Grafikkarte, sie ist beleuchtet und kommt mit dem Mausrad näher. Ein Doppelklick setzt sie zurück.
- Ein bewegter Skin frisst keinen Speicher mehr. Eine Sitzung konnte auf über zwei Gigabyte anwachsen.
- Ein Standard-Skin des Spiels auf dem Konto wird als getragen markiert statt kopiert, dasselbe Bild zweimal importiert ist ein Aussehen, und ein Bild, das kein Skin ist, wird schon bei der Auswahl abgelehnt.

### Das Fenster

- Knöpfe, die über der Titelleiste liegen, lassen sich auf einem schwebenden Fenstermanager drücken. Bisher zogen sie das Fenster.
- Der erste Klick auf ein Fenster, das nicht vorne liegt, ist ein Klick.
- Schließen des Fensters bei sichtbarem Symbol im Infobereich legt es dort ab. Ein Fenster wird nie in einen Infobereich gelegt, den es nicht gibt, und kommt von selbst zurück, wenn die Leiste verschwindet.
- Suchergebnisse und andere Antworten erscheinen sofort, wo sie auf eine Mausbewegung warteten.
- Eine Größenänderung leert kein halb ausgefülltes Anmeldeformular mehr.
- Der erste japanische, chinesische oder koreanische Titel, der ins Bild gescrollt wird, friert das Fenster nicht mehr ein, und das erste Öffnen eines Bildschirms lässt es nicht mehr ab und zu abstürzen.
- Ein bewegter Skin läuft flüssig, auch ohne dass die Maus sich bewegt, und das Fenster zeichnet jedes Bild einmal statt zweimal.
- Die Widget-Galerie friert bei einem Widget, das ein eigenes Bild nachlädt, nicht mehr ein.

### Speicher

Der Cache der Datenbanken des Launchers bleibt innerhalb von 32 MB, wo er auf Gigabytes wachsen konnte, und der Speicher, den ein Start belegt, wird binnen Sekunden zurückgegeben.

### macOS

- Der installierte Launcher startet wieder. Das Paket blieb seit 2.4.9 beim Start stehen.
- macOS fragt nicht mehr, ob der Launcher Geräte im lokalen Netz suchen darf. Er fragt das lokale Netz nichts.
- Ein Mac, dessen Grafik sich nicht nutzen lässt, zeichnet mit dem Prozessor, statt stehen zu bleiben, und Windows ebenso.
- Für Macs mit Intel-Prozessor gibt es keine Version. Die Bibliotheken für Video und für die Abzeichen in Beschreibungen werden dafür nicht mehr gebaut. 2.4.10 ist die letzte solche Version und läuft weiter.

### ARM

- Windows und Linux auf arm64 haben eigene Versionen, als Beta.
- Minecraft 1.12.2 und älter bekommt seine nativen Bibliotheken auf einem ARM-Mac und unter ARM-Linux, und eine Version, für die es keine gibt, sagt das vor dem Start, statt still zu sterben.

### Auf dem Handy

Die App startet und zeichnet ihren Startbildschirm. 2.4.10 beendete sich eine Sekunde nach dem Tippen. Forge ab 1.13 und NeoForge lassen sich auf dem Handy installieren: Ein Modpack auf NeoForge 1.21.1 braucht etwa zwei Minuten. Android ist weiterhin eine Beta, und die aus einem Vektordokument gezeichneten Abzeichen erscheinen dort weiterhin nicht.

### Eingabe und Wiederherstellung

- Ein über eine Eingabemethode geschriebenes Wort kommt im Feld an. Vorher kam es nirgends an, was alle betrifft, die japanisch, chinesisch oder koreanisch schreiben.
- Die beim Start gehaltene Umschalttaste für die Wiederherstellung funktioniert unter Wayland.
- Ein Launcher, der gar kein Fenster öffnen kann, meldet das mit einer Benachrichtigung in seiner eigenen Sprache: wo der Bericht liegt und wie er sich senden lässt.

### Entfernt

- Das Dorf ist nicht mehr eingebaut. Es wird als Modul der Pixeloberfläche ausgeliefert. Wer es als Hintergrund hatte, wählt einen anderen.
- Die Übernahme von Daten aus Aura, dem früheren Namen des Launchers. Wer diese Daten noch hat, startet einmal 2.4.10 oder kopiert den Ordner von Hand.

### Sonstiges

- Die Abzeichen in Beschreibungen zeichnet ein Renderer, den der Launcher mitbringt, mit ihren eingebetteten Symbolen und ohne grauen Saum.
- Die Info-Seite nennt die Bildwiederholrate des Bildschirms statt eines Punkte-pro-Zoll-Werts, der nie etwas gemessen hat.
- Stürzt die Oberfläche ab, während etwas gezogen wird, kommt der Mauszeiger zurück.

## [2.4.10] - 2026-12-10

2.4.10 ändert, wie die Anmeldung bei SmartyCraft funktioniert, bringt das Kopieren zurück und behebt eine lange Liste von Dingen, die kaputt oder langsam waren.

### Anmeldung bei SmartyCraft

Die Anmeldung läuft jetzt über einen eigenen Dienst von uns, statt dass der Launcher selbst das Protokoll von SmartyCraft spricht. Deren Seite ist für einige von euch nicht erreichbar, unser Dienst schon. Auch das Nachrichtenarchiv und wie dein Konto aussieht kommen darüber, sie sind also zurück für alle, die eine leere Leiste gesehen haben.

Was das bedeutet, offen gesagt: Bei der Anmeldung erhält der Dienst deinen Benutzernamen und dein Passwort. Das Passwort wird so gehasht, wie SmartyCraft es verlangt, in derselben Anfrage weitergereicht und verworfen. Es wird nirgends gespeichert, nicht protokolliert und nicht aufbewahrt, und eine Liste der Angemeldeten gibt es nicht.

Was der Launcher nicht mehr sendet: Das alte Anmeldeformular enthielt dein Betriebssystem, deine Java-Version und den Pfad, unter dem Java installiert ist, und unter Linux steht darin meist dein Benutzername. Nichts davon verlässt deinen Rechner mehr.

Die Anmeldung mit Zwei-Faktor-Schutz funktioniert, und der Launcher behauptet nicht mehr das Gegenteil. Wird ein Skin-Upload abgelehnt, sagt der Launcher in deiner Sprache, warum.

### Wenn dein Launcher sich nicht mehr aktualisiert hat

Ein vor Anfang Dezember installierter Launcher konnte kein danach erstelltes Update starten und lief einfach selbst weiter. Dieses Update kann er installieren.

### Kopieren

Kopieren von Text funktionierte nirgends im Launcher. Jetzt funktioniert es wieder.

### Video

- Beim Ziehen der Zeitleiste siehst du das Bild unterwegs, und losgelassen landet sie genau auf dem gewünschten Bild. Früher landete sie bis zu zwei Sekunden zu früh, und der Regler rutscht nach dem Loslassen nicht mehr zurück.
- Die Bedienelemente blenden sanft ein und aus.
- Der Ton eines Videos läuft als eigener Stream des Launchers, deshalb zeigt die Lautstärkeanzeige deines Systems ihn unter Nexira, als Video.
- Ein Video in der Beschreibung einer Mod spielt im Fenster, wie es eines in der Beschreibung eines Modpacks schon tat.

### Inhalte eines Modpacks auswählen

- Eine Zeile gedrückt halten und ziehen wählt einen Bereich ab der Startzeile, und zurückziehen gibt Zeilen wieder frei.
- Ziehen innerhalb einer laufenden Auswahl erweitert sie. Eine Zeile entfernst du mit einem Tippen.
- Ein Tippen wählt die Zeile, auf der es landet. Ein Tippen auf die obere Hälfte einer Zeile wählte früher die darüber.
- Escape hebt zuerst die Auswahl auf, erst der nächste Druck verlässt die Seite.

### Katalog und Seiten

- Gefragt, wohin ein Projekt soll, zeigte der Installationsdialog nichts und drehte sich endlos. Jetzt antwortet er.
- Eine Seite mit langer Beschreibung öffnet sich schnell. Was fast eine Sekunde dauerte, dauert jetzt ein Zehntel davon.
- Die Seite eines Modpacks beginnt zu laden, während dein Zeiger auf seiner Karte ruht, und ist nach dem Klick schneller bereit.
- Suchergebnisse bleiben stehen, bis die nächsten bereit sind, und die Listen haben eine Bildlaufleiste.
- Der Tab eines Projekts öffnet sich dort, wo du ihn verlassen hast, und ein Screenshot öffnet sich sofort.
- Ein Bild, das nicht geladen wurde, sieht anders aus als eines, das es nicht gibt.

### Konsole

Die Konsole spricht die Sprache der Oberfläche, ihr Cursor steht in der Zeile, in der du tippst, und die Folgen-Schaltfläche sagt, was ein Druck bewirkt.

### Sonstiges

- Die Leiste, die zeigt, was der Launcher gerade tut, sitzt in der Mitte des Fensters, etwas über dem unteren Rand.
- Das Hintergrundbild bewegt sich weiter, solange das Fenster sichtbar ist, auch ohne Fokus, und seine Parallaxe reicht weiter und kommt schneller zur Ruhe.
- Die Seite „Über“ lässt sich in einem niedrigen Fenster scrollen und zeigt die richtigen Versionen.
- Der Startbildschirm blendet ein, ohne dass sein Logo verrutscht.
- Ein leerer Startbildschirm steht mittig statt in einer Ecke.
- Die Einstellung, die das authlib eines Servers einsetzte, ist entfernt. Niemand hat sie benutzt.

## [2.4.9] - 2026-12-05

2.4.9 repariert zwei Seiten, die 2.4.8 kaputt gemacht hat, und ersetzt das Fenster, in dem der Launcher lebt.

### Garderobe und Profil

In 2.4.8 zeichnen die Seiten Garderobe und Profil gar nichts: Man sieht den Hintergrund hindurch, und der Launcher meldet, dass das Modul der Profilseite nicht gestartet ist. Beide funktionieren wieder. Von Ihren Daten ging nichts verloren, Ihre Skins und Ihr Konto waren die ganze Zeit da, nur ließen sich die Seiten nicht zeichnen.

### Das Fenster des Launchers

Der Launcher öffnet und zeichnet sein Fenster jetzt selbst, statt es sich von dem Toolkit zu leihen, in dem er geschrieben ist. Auffallen wird das vor allem dadurch, was nicht mehr schiefgeht.

- Unter Linux ist der Launcher jetzt ein echtes Wayland-Fenster, wo er vorher über die X11-Kompatibilitätsschicht lief. Fokus, Nach-vorne-holen und das Symbol, das Ihr Desktop für ihn zeigt, verhalten sich wie bei jedem anderen Fenster.
- Das Ziehen an der Titelleiste und an den Rändern übernimmt jetzt Ihr Desktop und nicht mehr der Launcher. Das Andocken an einen Bildschirmrand, an eine Bildschirmhälfte oder in ein Kachel-Layout funktioniert wie bei jedem anderen Programm, und das Fenster hinkt dem Zeiger beim Ziehen nicht mehr hinterher.
- Der Launcher verlangt etwas weniger vom Prozessor, während er einfach offen steht. Gemessen, indem beide Fassungen nacheinander auf einer Maschine liefen, mit demselben Fenster und auf derselben Seite, ohne Eingaben: vorher etwa ein Viertel eines Prozessorkerns, nachher etwa ein Fünftel. Die Grafikseite bleibt gleich, denn es wird dasselbe Bild gezeichnet. Ein minimiertes oder in den Infobereich gelegtes Fenster wird jetzt gar nicht gezeichnet.
- Dafür belegt er mehr Speicher als 2.4.8: rund 450 MB im Ruhezustand gegenüber 355, und für einen Moment beim Start deutlich mehr. Ein Teil davon liegt daran, wie ein aktualisierter Launcher verpackt ist, und nicht an der Umstellung selbst, und beides haben wir noch nicht auseinandergerechnet.
- Der Zeiger ändert wieder seine Form: eine Hand über allem, was sich anklicken lässt, ein Balken über auswählbarem Text und Pfeile an den Rändern, an denen gezogen wird.
- Das Scrollen folgt der Richtung, in die Sie das Rad drehen, und ein Touchpad mit umgekehrtem Scrollen wird ebenfalls berücksichtigt.
- Umschalt und Strg beim Klicken wirken wieder, sodass das Erweitern einer Auswahl und das Markieren mehrerer Einträge zurück sind.

### Bildschirme mit Skalierung

Wenn Ihr Bildschirm über 100 Prozent skaliert ist, was auf jedem Mac und auf vielen Notebooks der Fall ist, verhielt sich der Launcher schwer erträglich: Klicks landeten vor der Stelle, auf die Sie zielten, die Fensterränder ließen sich nicht greifen, die Schaltflächen in der Titelleiste lagen unter dem Ziehbereich Ihrer Arbeitsumgebung, und das Fenster kam bei jedem Start größer zurück, bis es den Bildschirm füllte. Das alles ist behoben, und das alles wurde auf einem Bildschirm mit doppelter Skalierung gemessen statt hergeleitet. Bei 100 Prozent ändert sich davon nichts, und genau deshalb blieb es so lange unbemerkt.

### Start auf einem Rechner ohne Grafiktreiber

Der Launcher startet jetzt auch dort, wo die Grafikkarte nicht erreichbar ist: in einer virtuellen Maschine, in einer Remotedesktop-Sitzung, auf einem Rechner, auf dem der Grafiktreiber noch nicht installiert ist. Dort zeichnet er mit dem Prozessor, das ist langsamer, funktioniert aber. Vorher startete er an solchen Stellen überhaupt nicht, ohne Fenster und ohne Erklärung.

### Aktualisierung

Nightly-Builds konnten sich nicht selbst aktualisieren: Der neue Build wurde gestartet und sofort beendet, jedes Mal, sodass ein Nightly auf seiner Version stehen blieb. Behoben. Wenn Sie ein Nightly verwenden, ist dies die Ausgabe, nach der es wieder weitergeht.

Auch der Wiederherstellungsmodus übersteht jetzt eine Aktualisierung. Auf einem aktualisierten Launcher wurde ein Start im Wiederherstellungsmodus nach anderthalb Minuten beendet und die Aktualisierung zurückgenommen, also genau das, was dieser Modus verhindern soll. Dasselbe galt für einen Launcher, dessen Start hinter einem Fenster mit der Meldung darüber scheiterte: Schuld bekam die Aktualisierung, und sie wurde zurückgenommen, obwohl die Ursache woanders lag.

Ein Launcher, der auf Ihrem Rechner überhaupt nicht starten kann, sagt das jetzt sofort und beendet sich. Bisher blieb anderthalb Minuten lang ein Absturzfenster stehen, ohne dass etwas geschah, und erst danach kam die Version zurück, die Sie hatten.

## [2.4.8] - 2026-12-03

2.4.8 ist vor allem ein Umbau unter der Haube. Die Oberfläche wird jetzt aus Modulen gebaut und von einem einzigen Dokument beschrieben, der Launcher aktualisiert sich in Teilen, Ladebildschirm und Wiederherstellung sind neu, und hinter allem lebt ein Pixel-Art-Dorf. Ein Umbau dieser Größe nimmt ein paar Dinge mit, sie stehen weiter unten. Wenn du deine Oberfläche in 2.4.7 umgestellt hast, lies zuerst den ersten Abschnitt.

### Wenn du deine Oberfläche umgestellt hast

Der Layout-Editor arbeitet jetzt mit einer neuen Beschreibung der Oberfläche, und Anordnungen aus 2.4.7 werden nicht übernommen. Beim ersten Start bekommst du die Standardoberfläche. Gelöscht wird nichts von dir: Die alte Anordnung bleibt unangetastet auf der Platte, zusammen mit dem, was deine Widgets enthielten, Notizen und Checklisten eingeschlossen, und ein Wechsel zurück zu 2.4.7 bringt alles so zurück, wie es war. 2.4.8 selbst liest sie nicht.

- Bildschirme, die du selbst angelegt hast, sind weg, und neue lassen sich nicht mehr anlegen. Jeder Bildschirm kommt jetzt von einem Modul.
- Vorlagen, die du in 2.4.7 gespeichert hast, stehen weiter im Editor, als älter markiert. Exportieren oder löschen geht, anwenden nicht. Die fertigen Vorlagen sind weg. Eine jetzt gespeicherte Vorlage enthält die ganze Oberfläche samt ihrem Aussehen.
- Wie die linke Leiste den offenen Bereich markiert, bleibt erhalten, ebenso „Weniger Bewegung“.
- Die Einstellung „Eigene Titelleiste“ wird nicht mehr gelesen, ein Fenster, das du auf die Titelleiste des Systems umgestellt hattest, öffnet sich also wieder mit der des Launchers. Die Wahl steht jetzt im Menü „Fenster“ des Editors und gilt ab dem nächsten Start. Sie ist eine Änderung wie jede andere und stellt die Oberfläche deshalb auch auf manuelle Bearbeitung um (siehe unten).
- Der Schalter „Unschärfe hinter Flächen“ ist weg, und Flächen, die eine Unschärfe verlangen, bekommen sie.

Die erste Änderung im Editor fragt jetzt nach, bevor sie greift: Sie stellt die Oberfläche auf manuelle Bearbeitung um, und danach erreichen dich Änderungen an der Standardoberfläche in späteren Versionen nicht mehr. Das Zurücksetzen auf die Standardoberfläche im Zurücksetzen-Menü des Editors löscht deine Anordnung endgültig und schaltet diese Änderungen wieder ein. Ein Rückgängig, das genau bei der Standardoberfläche landet, tut dasselbe ohne Nachfrage. Außerdem ordnet der Editor jetzt alles auf einmal an, ohne Reiter pro Bereich, und das Widget-Panel sagt, ob eine Änderung auf jedem Bildschirm oder nur auf diesem zu sehen ist.

### Das Dorf

Wenn kein eigenes Bild als Hintergrund gesetzt ist, zeichnet der Launcher jetzt ein Pixel-Art-Dorf hinter allem, und die Flächen werden darüber zu Glas, wie über einem Bild. Es lebt nach deiner Ortszeit: Sonne und Mond ziehen nach der Uhr über den Himmel, der Mond in seiner echten Phase, mit eigenen Farben für Tag, Dämmerung und Nacht, ziehenden Wolken, rauchenden Schornsteinen und erleuchteten Fenstern. Von Dezember bis Februar ist Winter: Schnee fällt in Schichten und häuft sich auf den Hügeln, weht zu Verwehungen und rutscht ab, liegt auf Dächern und Fichten, Eiszapfen hängen von der Traufe, nachts gibt es Polarlicht, und zum Jahreswechsel wird eine Fichte geschmückt und eine Girlande aufgehängt. Sommernächte haben Glühwürmchen und Sommertage Vögel. Jemand geht den Weg zwischen den Häusern entlang und geht ab und zu hinein.

Es folgt dem Mauszeiger. Die Ebenen neigen sich ein wenig, wenn er sich bewegt, und ein schneller Schwung wirbelt den Schnee auf. Wo das Dorf zwischen den Flächen zu sehen ist, kannst du die Sonne oder den Mond packen und über den Himmel ziehen, und losgelassen kehren sie langsam zur Uhr zurück. Zwischen zwei Häusern brennt vom Abend bis in die Nacht ein Lagerfeuer, und ein Klick legt ein Holzscheit nach, auch tagsüber. Im Winter formt ein Klick einen Schneeball, und beim Loslassen fliegt er, der Passant sollte also lieber in Bewegung bleiben. In einer dunklen Nacht zieht ab und zu eine Sternschnuppe über den Himmel, und um Mitternacht an Silvester gibt es ein Feuerwerk.

Das Dorf hält still, solange das Fenster minimiert ist oder keinen Fokus hat und solange „Weniger Bewegung“ an ist. Ein eigenes Bild nimmt weiterhin seinen Platz ein. Einen Schalter für einen schlichten Hintergrund gibt es noch nicht, und das Dorf macht keinen Ton.

### Den Launcher aktualisieren

Ab dieser Version aktualisiert sich der Launcher in Teilen. Eine Version ist in die Java-Laufzeit, die Bibliotheken und den eigenen Code des Launchers aufgeteilt, jedes Teil signiert, und ein Update lädt nur die Teile, die sich geändert haben. Die neue Version wird neben der laufenden zusammengesetzt und übernimmt beim nächsten Start, ein mittendrin abgebrochenes Update lässt deinen Launcher also, wie er war, und startet die neue Version nicht, geht der Launcher von selbst zur vorherigen zurück. Ohne Netz wartet er darauf, statt mit einem Fehler aufzugeben.

In den Einstellungen wählst du, wann ein Update geladen wird: wenn ich frage, im Hintergrund (Standard) oder beim Start. Beim Start wartet der Ladebildschirm auf eine Version, die schon unterwegs ist, zeigt, wie schnell sie kommt und wie lange es noch dauert, und bietet an, sofort zu starten, während der Download weiterläuft. Wie bisher fragt der Launcher GitHub nach der neuesten Version, und die Teile kommen von dort.

Das Update auf 2.4.8 selbst kommt noch auf dem alten Weg, als eine Datei. Die Handy-Version aktualisiert sich noch nicht selbst.

### Ladebildschirm und Wiederherstellung

Der Ladebildschirm ist ruhiger geworden: das Zeichen und der Name des Launchers, eine dünne Linie, die sich beim Start füllt, und was er gerade tut, mit ehrlichen Prozent, in den Farben deines Themes. Der Pixelrahmen und das gerasterte Ausblenden sind weg.

Wenn der Launcher nicht starten kann, öffnet sich der Fehler als kleiner Desktop aus Fenstern, mit einer Benachrichtigung in der Ecke: was schiefging, das Ende des Logs und die Wiederherstellungsaktionen. Die Fenster lassen sich ziehen, einklappen und schließen, und ein Klick auf die Benachrichtigung holt sie zurück. Die Wiederherstellung bietet Schalter für die Teile deines Systems, die der Launcher benutzt (Tray, Benachrichtigungen, Videohintergründe, Schlüsselbund), und vier Zurücksetzungen, von denen jede sagt, was sie löscht, und vorher noch einmal fragt. Die Wiederherstellung, die du selbst öffnest, und die nach wiederholten Abstürzen sind derselbe Desktop.

Nach einem Absturz kommt die Oberfläche eine Seite vor der zurück, auf der sie abgestürzt ist, und nach einem zweiten Absturz in Folge auf der Startseite, eine kaputte Seite reißt also nicht mehr jeden Neustart mit. Fenster, die neben dem Hauptfenster geöffnet waren, schließen sich nach einem Absturz.

### Themes und Aussehen

- Lotus ist jetzt eine Übertragung des Lotus-Themes für die IDEs von JetBrains, dunkel und hell. Wer Lotus Dark benutzt hat, ist jetzt auf Lotus.
- Neu ist Signal: neutrale Grautöne mit einem Rot, dunkel und hell.
- Cyberpunk, Vaporwave, Matrix, Synthwave und Neon Dreams sind nicht mehr dabei. Wer eines davon benutzt hat, ist jetzt auf dem Standard-Theme.
- Themes werden in den Farben gezeichnet, die ihre Autoren gewählt haben. Früher hat der Launcher Textfarben von sich aus verschoben, um einen Kontrastwert zu erreichen, und manche Themes sahen dadurch anders aus. Ein eigenes Theme wird jetzt ebenfalls genau so gezeichnet, wie du es geschrieben hast.
- Über Knöpfen zeigt der Mauszeiger die Hand aus dem Cursor-Theme deines Systems, und alle Fortschrittsbalken im Launcher sehen gleich aus. Das Menü, das ein Rechtsklick im Log, in einem Textfeld oder über Text öffnet, ist das eigene des Launchers, in deinem Theme.
- Der Download-Balken eines Videos liest sich in einem hellen Theme nicht mehr verkehrt herum.
- Die Inhaltsliste eines Packs liegt auf einer Fläche, jede zweite Zeile ist abgesetzt, und eine Bildlaufbewegung, die ausläuft, hält auf einer ganzen Zeile.

### Fenster, Menüs und Tasten

- Die Konsole öffnet sich in einem eigenen Fenster neben dem Hauptfenster und bleibt offen, wenn das Hauptfenster in den Tray geht. Auf dem Handy öffnet sie sich wie bisher über dem Launcher.
- Menüs, Listen, Tooltips und Dialoge im Fenster stapeln sich richtig: Ein Menü aus einem Dialog liegt über ihm, Escape schließt zuerst das oberste, und die Tastatur kehrt dorthin zurück, wo es geöffnet wurde.
- Zurück, über die Seitentaste der Maus oder die Zurück-Geste am Handy, geht durch die besuchten Seiten und führt nie aus dem Launcher hinaus. Die Seite eines Packs, das du inzwischen gelöscht hast, wird übersprungen.
- Links in Beschreibungen und auf allen anderen Seiten öffnen sich nur, wenn sie Webadressen sind.
- Beenden bei laufendem Spiel holt erst das Fenster hervor und fragt dann.
- Die Aktion einer Benachrichtigung öffnet sich im Hauptfenster und bringt es nach vorn.

### Anmelden und Tippen

- Das Passwortfeld hat ein Auge, damit du vor dem Anmelden prüfen kannst, was du getippt hast. Kopieren aus dem Feld bleibt in beiden Fällen gesperrt.
- Der Code der Zwei-Faktor-Anmeldung nimmt nur Ziffern, und Enter direkt nach der letzten Ziffer schickt den ganzen Code.
- Mit einer Eingabemethode geht ein Wort, das direkt vor Enter bestätigt wird, nicht mehr verloren, und das Passwortfeld zeigt seinen letzten Buchstaben nicht mehr kurz an.
- Ein Rückgängig oder Wiederholen in einem Textfeld, auf das sofort Enter folgt, schickt das, was das Feld zeigt.
- Kann sich das gespeicherte Konto beim Start nicht anmelden, bleibt der Launcher abgemeldet und sagt das, statt ewig zu laden.
- Ein Konto direkt nach der Wahl eines anderen zu entfernen, konnte dich wieder im entfernten anmelden. Das passiert nicht mehr.

### Packs und Downloads

- Ein Download, der verstummt, wird nach dreißig Sekunden aufgegeben und neu versucht, statt eine Installation zehn Minuten aufzuhalten. Auf einer Verbindung, die oft abreißt, aber noch Daten bewegt, läuft ein Download weiter, solange er vorankommt, und ein abgerissenes Stück macht dort weiter, wo es aufgehört hat.
- Eine Installation, die fehlschlägt oder abgebrochen wird, behält, was sie geladen hat, und der nächste Versuch oder ein anderes Pack, das dieselbe Datei braucht, macht dort weiter. Aufbewahrte Dateien verschwinden nach sieben Tagen und belegen nie mehr als 4 GB.
- Cleanroom 0.7 lässt sich installieren, vorher ging das mit keinem 0.7-Build. Ein 64-Bit-PC lädt außerdem nicht mehr die ARM- und RISC-V-Fassungen einiger Bibliotheken.
- Pack-Cover erscheinen sofort aus dem letzten Start statt erst nach einem Platzhalter, ein Cover, das der Mirror geändert hat, zeigt sein neues Bild, und die Cover installierter Packs werden geladen, bevor du sie öffnest.
- Ein abgekoppeltes Pack behält sein Cover. Ein abgekoppeltes Pack vom Mirror oder von Modrinth lässt sich wieder an seine Quelle anbinden: Zuerst siehst du, was entfernt und geändert wird, dann wechselt es wie bei einem Update auf den Build der Quelle.
- Unter Windows und macOS wurde ein Mod, den das Pack mit anderer Groß- und Kleinschreibung nennt als die Datei auf der Platte, etwa JEI.jar gegen jei.jar, vor einem Start als fremd gelöscht. Jetzt bleibt er.
- Dateien, die der Mod-Loader aus einem Mod auspackt, bleiben nur, wenn sie zu dem passen, was dieser Mod mitbringt, eine veraltete oder halb geschriebene Kopie wird also ersetzt statt geladen.

### Android

- Eine Datei über die Dateiauswahl des Handys zu wählen, funktioniert beim Importieren eines Packs, beim Hinzufügen von Mods, beim Hochladen eines Skins und bei der Musikauswahl. Eine Datei, die die Auswahl ohne Pfad übergab, ging vorher verloren.
- Unter Android 12 konnte Durchsuchen nicht auf Modrinth suchen, und an einigen weiteren Stellen wurden Aufrufe benutzt, die Handys vor Android 14 nicht haben. Behoben.
- Zurück schließt den Launcher nie, und Escape auf einer Tastatur schließt Dialoge, Menüs und Seitenleisten.
- Dialoge, Seitenleisten und die Versionsauswahl enden über der Bildschirmtastatur, ihre Knöpfe bleiben also beim Tippen erreichbar, und Konsole und Versionsauswahl passen auf einen Handybildschirm.
- Die App hat ein adaptives Symbol, das den Themen-Symbolen des Systems folgt.
- Die Daten des Launchers bleiben aus Cloud-Backups und der Übertragung auf ein anderes Handy heraus, weil sie Anmeldegeheimnisse enthalten, die nur auf diesem Handy funktionieren.

### Module

Fast alles, was der Launcher zeigt, ist jetzt ein eigenes Modul: die Seiten, die Konsole, die Benachrichtigungen, die Musikplayer, die Neuigkeiten, das Update und das Dorf. Im Alltag ändert das wenig, aber es entscheidet, was ein Modul darf.

- Ein Modul sieht, was ein anderes anbietet, nur wenn es erklärt, dass es das braucht, und ein Modul aus einer jar sieht nichts vom eigenen Code des Launchers.
- Module können Hintergründe, Quellen für Durchsuchen (eine Quelle aus einer jar kann Packs zeigen, aber nicht installieren) und ihre eigenen Worte mitbringen.
- Ein Modul, das auf ein anderes wartet, sagt in der Modulliste, warum, mit einem Knopf, der einschaltet, worauf es wartet.
- Module, die für 2.4.7 gebaut wurden, laden in 2.4.8 nicht und müssen dafür neu gebaut werden.

Jedes Wort, das der Launcher zeigt, lässt sich jetzt ändern und eine eigene Sprache hinzufügen, mit einfachen Textdateien im Ordner translations im Datenordner des Launchers. Die Dokumentation hat eine Seite dazu.

### Entfernt

- Die fertigen Layout-Vorlagen, eigene Bildschirme und das Anwenden von Vorlagen aus 2.4.7 (siehe erster Abschnitt).
- Die Einstellungen „Unschärfe hinter Flächen“ und „Eigene Titelleiste“. Die Wahl der Titelleiste ist in den Editor gewandert.
- Die Neon-Themes: Cyberpunk, Vaporwave, Matrix, Synthwave und Neon Dreams.
- Die Aprilscherze am ersten April, darunter der Schließen-Knopf, der vor dem Mauszeiger davonlief.
- Die Kommandozeilen-Fassung des Launchers, die nie zu den Downloads gehörte.

### Alles andere

- Auf dem Desktop landeten die Logs des Launchers in einem temporären Ordner statt in seinem Datenordner, und das Diagnosepaket hatte keine. Jetzt landen sie im Datenordner. Das Paket schreibt außerdem deinen Home-Ordner in jeder Datei als ~, Logs und Absturzberichte eingeschlossen.
- Jeder Teil der Einstellungen liegt in einer eigenen Datei, und Sprache, Theme und dunkler Modus, die du wählst, überstehen einen Schritt zurück zu 2.4.7 und wieder vor.
- Textgrößen im ganzen Launcher folgen der Schriftskala, ein paar Überschriften in Großbuchstaben lesen sich normal, und unterwegs ist viel Kleinkram repariert worden, wie das eben so ist, wenn man das Ganze auseinandernimmt und wieder zusammensetzt.

## [2.4.7] - 2026-11-11

2.4.7 bringt zu Ende, was die Beta angefangen hat: Durchsuchen findet Mods, Ressourcenpakete und Shader, und das Installieren in ein Pack wird ordentlich erledigt. Seit der Beta sind ein Handy, ein Fenster, das sich unter Windows endlich benimmt, und eine lange Liste von Korrekturen dazugekommen.

### Android, in der Beta

Nexira läuft auf Handys mit 64-Bit-ARM und Android 12 oder neuer. Die APK liegt auf der Release-Seite neben den anderen Downloads. Derselbe Startbildschirm, dieselbe Bibliothek, Durchsuchen und dieselben Einstellungen, für ein Handy in jeder Haltung angeordnet, und die Spiele laufen auf dem Handy selbst: Der Launcher holt ein Java und die Grafikbibliotheken für Android, gibt dem Spiel ein Vollbildfenster und reicht ihm deine Finger, eine Maus oder eine Tastatur weiter. Mit dem Mod TouchController im Pack bekommst du richtige Bildschirmsteuerung. Auf dem Handy braucht ein Spiel LWJGL 3: Minecraft ab 1.14, dazu Packs für 1.12.2 und 1.7.10 mit Cleanroom oder lwjgl3ify. Forge ab 1.13 und NeoForge gibt es dort noch nicht. Es ist eine Beta: Rechne mit Ecken und Kanten und sag uns, wo sie sind.

### Durchsuchen und Installieren

Alles, was die Beta gebracht hat, ist da: Mods, Ressourcenpakete und Shader von Modrinth neben Packs, Filter wie bei Modrinth selbst, Installieren direkt in ein Pack mit allem, was es braucht, und Pack-Seiten, die wie die eines Mods funktionieren. Dazu kommt:

- Eine Installation, der eine benötigte Abhängigkeit fehlt, sagt das auf der Karte und im Installationsdialog, nicht nur auf der Projektseite.
- Eine Abhängigkeit, die im Pack ist, aber ausgeschaltet, zählt nicht mehr als vorhanden, und eine Bibliothek, die schon unter einem anderen Dateinamen im Pack liegt, wird nicht ein zweites Mal hinzugefügt.
- „Erneut versuchen“ installiert die Version, die fehlgeschlagen ist, nicht die neueste. Ein Link von einem Projekt zum nächsten behält das Pack, in das du installiert hast.
- Ein Modpack lässt sich nicht mehr als Mod in ein Pack installieren.
- Wer zu einer Suche zurückkehrt, findet sie so vor, wie er sie verlassen hat, und hat sich das Pack inzwischen geändert, liest die Suche es neu.
- Um herauszufinden, in welche Packs ein Projekt passt, schickt der Launcher Modrinth keine Liste aller Dateien aller Packs mehr. Das wird auf deinem Rechner ausgerechnet.

### Hivens-Packs

Ressourcenpakete und Shader, die mit einem Pack kommen, behalten deine Wahl über Updates, Rückrollen und Reparaturen hinweg, auch eine Wahl, die du getroffen hast, während das Spiel die Datei offen hatte. Und ein Pack, über das sich gerade nichts Näheres erfahren lässt, hält seine eigenen Dateien gesperrt, statt sie zum Ersetzen anzubieten.

### Das Fenster

Unter Windows benimmt sich das Launcher-Fenster jetzt wie jedes andere: Du ziehst es an der oberen Leiste, änderst die Größe an jeder Kante und dockst es an den Bildschirmrand an, und maximiert verdeckt es die Taskleiste nicht mehr. Die hellen Streifen, die beim Größeändern an einer Kante aufblitzten, sind weg, die Knöpfe in der Ecke sind scharf gezeichnet, und das Fenster öffnet sich so, wie du es verlassen hast, maximiert oder da, wo du es hingestellt hast. Benachrichtigungen erreichen den Desktop, wenn der Launcher mit dem Installer installiert ist. Unter Linux bewegt ein Desktop, der Fenster selbst bewegt, jetzt auch den Launcher und ändert seine Größe, mit seinem eigenen Andocken, und das Fenster öffnet sich nicht mehr bildschirmgroß mit der Oberkante über dem Rand.

### Tippen

Auf einem langsamen Rechner verloren Textfelder Buchstaben, die in normalem Tempo getippt wurden, und das Leeren eines Feldes konnte Text übrig lassen. Jetzt bleibt jeder Buchstabe.

### Module

Widget-Module bringen jetzt mehr als Widgets: Vollbildeffekte, Themes und Partikelfelder, jedes mit eigenen Einstellungen und eigenen Worten in deiner Sprache. Die Beispielmodule bringen ein Kaleidoskop, einen alten Röhrenmonitor-Look, einen Glitch, zwei Themes und zwei Partikelfelder mit. Die Effekte kommen mit einer Warnung für alle, die empfindlich auf Flackern reagieren.

### Alles andere

- Ein Download, der mittendrin abbricht, macht dort weiter, wo er stehen geblieben ist, statt von vorn anzufangen.
- Ein Java, das nicht startet, wird erkannt, bevor es deins ersetzt, und der Launcher sagt, warum, statt das Archiv für beschädigt zu erklären.
- Solange sich dein gespeichertes Konto beim Start noch anmeldet, sagt „Spielen“ genau das und wartet, statt eine Anmeldung oder ein Offline-Spiel anzubieten.
- Ein Klick auf den Rand eines Textfelds landet im Feld, das Leeren der Suche in Durchsuchen lässt den Cursor drin, und die Konsole behält ihre Tastenkürzel nach einem Klick auf ihre Leiste.
- Suchergebnisse stapeln sich nicht mehr ewig auf der Platte, und ein paar Dutzend kleinere Dinge sind unterwegs auch repariert worden, wie das halt so ist, kennst du ja.

## [2.4.7-beta] - 2026-10-09

### Durchsuchen

Durchsuchen findet jetzt nicht nur Packs, sondern auch Mods, Ressourcenpakete und Shader von Modrinth.

- **Filter** rechts funktionieren wie bei Modrinth selbst: Spielversion, Loader, Kategorien, Umgebung, Lizenz und, na ja, halt der ganze Rest, der da so ist. Gewählte Versionen falten sich unter der Suche zu Bereichen wie „1.20.x“ zusammen.
- **Installieren in ein Pack.** Wähle ein Pack, und seine Spielversion und sein Loader werden zu Filtern. Was es schon hat, lässt sich ausblenden, und der Knopf auf einer Karte installiert direkt hinein. „Projekte finden“ im Inhalt-Tab öffnet Durchsuchen schon auf dieses Pack ausgerichtet.
- **Ohne gewähltes Pack** fragt die Installation, wohin, zeigt für jedes Pack, ob es passt, und kann ein neues für das Projekt anlegen.
- **Tags sind anklickbar.** Eine Kategorie, ein Loader oder eine Version auf einer Projektseite öffnet Durchsuchen mit diesem Filter.

### Mods installieren

Eine Installation nimmt das neueste Release, das auf deinem Pack läuft, und nicht den Build, den der Katalog zufällig zuerst aufgelistet hat. Packs mit Quilt nehmen Fabric-Mods, Packs mit NeoForge 1.20.1 nehmen Forge-Mods.

Benötigte Abhängigkeiten kommen von selbst mit, Ressourcenpakete und Shader landen in ihren eigenen Ordnern, und eine neue Version eines Mods ersetzt die alte, statt daneben zu liegen. Wenn etwas nicht reinging, sagt die Installation, was und warum, statt so zu tun, als wäre alles gut. Dateien, die das Pack selbst abgelegt hat, rührt sie nicht an: Ein Update des Packs würde sie ohnehin zurückbringen.

Während etwas installiert wird, sagt „Spielen“ das und wartet, und in ein Pack, dessen Spiel läuft, wird nichts installiert.

### Hivens-Packs

Ressourcenpakete und Shader, die mit einem Pack vom Hivens-Spiegel kommen, richten sich jetzt nach dem Pack, so wie seine Mods. Pflichtige sind immer an. Optionale schaltest du im Inhalt-Tab und in den Einstellungen des Packs an und aus, und die Wahl übersteht ein Update und eine Reparatur: Ein ausgeschaltetes Ressourcenpaket kam früher nach einem Update zurück, neben seiner eigenen ausgeschalteten Kopie. Eigene Ressourcenpakete und Shader fügst du wie bisher hinzu, schaltest sie aus und löschst sie, wie du willst.

### Seiten

- Die Seite eines Packs in Durchsuchen ist jetzt wie die eines Mods aufgebaut: dieselben Tabs, eine Versionstabelle, aus der sich jede installieren lässt, die Änderungen und die Galerie, die Details im rechten Bereich.
- Ein Mod, den Modrinth nicht kennt, bekommt seine Seite aus dem Register des Hivens-Spiegels: Name, Autoren, Abhängigkeiten und die Packs, in denen er steckt.

### Kleinigkeiten

Die Ausklapplisten im ganzen Launcher sind neu gemacht: größere Zeilen, die aktuelle Wahl hervorgehoben, und der Knopf bleibt hell, solange seine Liste offen ist. Eine Kleinigkeit, aber eine schöne. Für uns jedenfalls.

## [2.4.6] - 2026-10-07

### Musik

Es gibt jetzt zehn Player-Widgets statt vier, und du wählst den, der zu seinem Platz passt. Neben der Karte mit dem Cover als Hauptsache, der, die die Farbe der gerade laufenden Platte annimmt, der schlichten Anzeige und der, die sich mit dem Stück füllt, gibt es eine Kachel, auf der nichts als das Cover steht, bis der Zeiger darauf liegt, eine Schallplatte, ein Token in der Größe einer einzelnen Zelle und mehrere, die um die Form des Stücks selbst herum gebaut sind. Die bisherige Musikkarte auf der Startseite wird durch die Cover-Karte ersetzt und behält ihren Platz auf dem Bildschirm.

Vier davon zeichnen das Stück. Der Launcher liest die Datei einmal und ermittelt ihre Form, sodass du die Umrisse genau dieser Musik siehst und nicht einen Balken, der sich füllt, und der bereits gespielte Teil ist eingefärbt. Das dauert etwa eine Sekunde pro Datei, einmalig, im Hintergrund, und eine Datei, die sich nicht vermessen lässt, bleibt einfach flach und hinterlässt kein Loch.

Die Warteschlange und deine Stelle darin sind nach einem Neustart noch da, und es wird nichts geöffnet, bevor du auf Wiedergabe drückst.

Dein Desktop weiß jetzt, was läuft. Medientasten funktionieren, das Medien-Widget zeigt Titel, Interpret und Cover, und seine Knöpfe steuern den Launcher. In der Lautstärkeanzeige des Systems erscheint der Ton als Nexira mit einem eigenen Symbol statt als namenloser Java-Prozess, sodass du ihn einzeln leiser stellen, auf eine andere Ausgabe legen oder eine Effektregel darauf richten kannst.

Jede Fortschrittsanzeige reagiert auf einen Druck und folgt einem Ziehen, wo immer sie steht: ein Balken, die Form des Stücks, dieselbe Form hochkant, der Ring um eine Schallplatte oder der ganze Körper einer Karte.

Und eine lange Liste von Kleinigkeiten. Ein Klick auf eine Anzeige trifft jedes Mal statt etwa in der Hälfte der Fälle. Das Ziehen um die Schallplatte folgt weiter der Hand, statt stehen zu bleiben, sobald sie über den Rand gerät. Ein Titelwechsel lässt die Suchleiste nicht mehr mit der Länge des vorherigen Titels rechnen, sodass ein Klick auf die Mitte eines kurzen Stücks nicht mehr an dessen Ende springt. Uhr und Balken stimmen überein. Ein Titel ohne Tags behält einen Namen und benennt sich beim Laden nicht mehr um. Der Wiedergabeknopf auf der Cover-Karte ist im dunklen Erscheinungsbild lesbar. Ein leerer Player öffnet eine Datei überall, wo du ihn anklickst, auch bei Breiten, in denen sein Cover-Quadrat nicht gezeichnet wird.

### Packs und Spielen

Ein Pack, das an keinen Server gebunden ist, startet jetzt immer offline. Bisher konnte es die Sitzung des Kontos erhalten, mit dem du angemeldet warst, und eine Mod in diesem Pack konnte sie an sich nehmen. Die Offline-Anmeldung im Profil funktioniert jetzt und bleibt nach einem Neustart erhalten.

Die Schaltfläche „Spielen“ sagt jetzt, warum du nicht spielen kannst: Das Pack wird aktualisiert, seine Dateien werden geprüft, ein anderes Spiel läuft oder du musst dich anmelden. Während einer Aktualisierung wird die Schaltfläche selbst zum Fortschrittsbalken. In den Widgets „Pack-Hero-Karte“ und „Schnellstart“ kannst du wählen, wo die Erklärung steht: in der Schaltfläche oder daneben.

Ein Pack von Grund auf zu erstellen ist einfacher. Die Loader-Version wird aus einer Liste dessen gewählt, was dieser Loader für deine Minecraft-Version tatsächlich veröffentlicht, mit markiertem empfohlenem Build und markierten Betas, und ein leeres Feld bedeutet weiterhin die neueste. Cleanroom und lwjgl3ify stehen jetzt ebenfalls in der Loader-Liste. Hat ein Loader nichts für die gewählte Version, oder gibt es die Minecraft-Version nicht, sagt der Launcher das sofort und nicht erst, nachdem das ganze Spiel heruntergeladen ist.

Ein Pack merkt sich jetzt die Loader-Version, mit der es installiert wurde. Vorher wechselte ein Pack ohne sie still zu jedem neuen Loader-Release, konnte Forge beim nächsten Start neu installieren und brauchte zum Starten das Internet. Jetzt startet es nach dem ersten Spielen mit jedem Loader auch offline.

NeoForge lässt sich auf Minecraft 1.20.1 und den neuen 26.x-Versionen installieren, wo es vorher scheiterte.

Ein Pack lässt sich nicht löschen, solange sein Spiel läuft oder es aktualisiert wird, und die Löschen-Schaltfläche sagt warum. Beim Löschen verschwinden auch die Sicherungen für ein Zurücksetzen, die vorher für immer auf der Platte blieben.

Ein Pack, das du löschst, während der Launcher im Hintergrund Packs aktualisiert, bleibt gelöscht. Vorher konnte das Update das ganze Pack wieder auf die Festplatte schreiben, wo es Platz belegte, ohne in der Bibliothek aufzutauchen.

Ein in eine lokale Kopie gelöstes Pack gehört jetzt ganz dir: Mods, die du hinzufügst, bleiben, wo sie vorher beim nächsten Start entfernt wurden.

Der Inhalts-Tab zeigt einen Mod nur einmal, auch wenn seine aktive und deaktivierte Kopie beide im Ordner liegen. Das Aktivieren eines Mods holt keine alte Kopie mehr zurück, und eine Datei, deren Kopieren abgebrochen wurde, bleibt nicht halb geschrieben im Mod-Ordner liegen.

Ein Update zurückzusetzen oder die Einstellungen eines Packs zu ändern, während etwas anderes es verändert, setzt Spielzeit, Notizen und andere Einstellungen nicht mehr zurück.

Ein Mod, den du während des Spielens deaktivierst, ist beim nächsten Start deaktiviert, wo er vorher weiter geladen werden konnte.

Wird der Launcher bei laufendem Spiel beendet, fragt er, ob das Spiel weiterlaufen oder beendet werden soll, und zählt die Spielzeit in beiden Fällen.

Ein Spiel aus dem Launcher zu stoppen wartet, bis es wirklich geschlossen ist, bevor „Spielen“ zurückkommt. So lässt sich keine zweite Kopie über eine noch speichernde starten, und die gespielte Zeit wird gezählt.

Stoppst du einen Start, während das Spiel noch vorbereitet wird, bleibt kein Fehler mehr auf dem Knopf „Spielen“ stehen, und ein zweites Spiel kann nicht neben dem ersten starten.

Ein unterbrochenes Update, ob abgebrochen, durch das Schließen des Launchers oder einen Stromausfall, stellt das Pack genau so wieder her, wie es war, statt es halb aktualisiert zu lassen.

### Konten und Anmeldung

Konten mit Zwei-Faktor-Anmeldung fragen den Code einmal ab. Dauerte die Vorbereitung eines Packs länger als eine halbe Minute, meldete sich der Launcher nach deiner Codeeingabe erneut an, was den Code ungültig machte und einen neuen verlangte. Eine langsame Verbindung schickt dir außerdem keinen zweiten Code mehr und meldet einen richtigen Code nicht mehr als falsch.

Meldest du dich von Hand an, während der Launcher noch dein gespeichertes Konto versucht, bleibt das Konto, das du gewählt hast. Gespeicherte Konten überstehen es, wenn der Launcher mitten im Speichern geschlossen wird. Der Schlüssel, mit dem dein SmartyCraft-Konto Aktionen signiert, liegt jetzt mit deinem Passwort im System-Schlüsselbund statt in einer einfachen Datei. Wechselst du danach zu einer älteren Version zurück, melde dich erneut an, bevor du einen Skin hochlädst.

Das Hochladen eines Skins funktioniert auch, nachdem du gespielt hast. Die Garderobe importiert deinen eigenen SmartyCraft-Skin und nicht mehr den eines SmartyCraft-Spielers, der zufällig so heißt wie dein Microsoft-Konto.

Eine SmartyCraft-Anmeldung, die der Launcher nicht abschließen kann, sagt das jetzt bei der Anmeldung. Vorher startete das Spiel trotzdem und scheiterte am Server ohne jede Erklärung.

Den Launcher nach einer neueren Version zu öffnen, schreibt deine gespeicherten Konten nicht mehr in einem älteren Format um. Er sagt dir, dass Änderungen daran nicht erhalten bleiben.

Von allem abmelden meldet dich wirklich ab: Der nächste Start meldet dich nicht mehr offline unter deinem alten Offline-Namen an. Das Profil friert nicht mehr ein, während der System-Schlüsselbund langsam antwortet.

### Privatsphäre

Absturzberichte und Diagnosepakete enthalten deinen Kontonamen nicht mehr, und der Launcher lässt die Anmeldung los, die er einem Spiel übergeben hat, sobald es geschlossen ist. Ein Pack kann den Launcher nicht mehr von einer unverschlüsselten Adresse laden lassen. Ein Mod-Update, das beschädigt ankommt, wird erneut heruntergeladen, statt fehlzuschlagen.

Der Kommandozeilen-Launcher gibt dein Anmeldetoken nicht mehr aus, und ein Absturzbericht setzt deinen Kontonamen nicht mehr in die Adresse der Seite, die er öffnet. Unter macOS lässt dich ein Launcher-Update, das beim Kopieren scheitert, nicht mehr ohne Launcher zurück.

### Alles andere

Unter Linux wird ein Launcher-Update, das kurz nach dem Start abstürzt, rückgängig gemacht, und die vorherige Version kommt von selbst zurück. Vorher wurde die alte Version zwei Sekunden nach dem Start der neuen gelöscht, sodass eine Version, die ihr Fenster öffnete und dann abstürzte, nichts zum Zurückkehren übrig ließ.

Eine Reihe kleiner Dinge, die an einer Stelle funktionierten und an der nächsten nicht, funktionieren jetzt an beiden. Ein Mod, den du installierst, wird samt allem, was er braucht, fertig installiert, auch wenn du die Seite verlässt, und ein Skin, den du in der Garderobe anwendest, kommt an, auch wenn du vor der Antwort weggehst. Das Hochladen eines Skins funktioniert auch direkt, nachdem der Launcher dich von selbst angemeldet hat. Ein gespeichertes Layout zu laden behält die Bildschirme, die du selbst angelegt hast, und lässt sich rückgängig machen. Ein Ziehen im Editor, das du mit Esc abbrichst, lässt den Mauszeiger nicht mehr versteckt zurück, und eine beschädigte Layout-Datei schickt den Launcher nicht mehr in eine Neustart-Schleife. Eine Layout-Datei, die sich nicht lesen lässt, bleibt erhalten, statt bei der ersten Änderung durch das Standard-Layout ersetzt zu werden, und der Launcher sagt dir das.

Ein Video von YouTube oder Vimeo spielt nicht mehr ein Bruchstück von sich statt des ganzen Videos, und das Spulen in einem Video endet nicht mehr mit einem Fehler. Listen mit Loader-Versionen und Neuigkeiten, die hängen, geben jetzt nach zwanzig Sekunden auf, statt zehn Minuten zu laden. Ein Modul, das du im Wiederherstellungsmodus abschaltest, bleibt aus, und ein gestopptes Spiel beendet auch alles, was es gestartet hat.

Wenn du das Design, die Sprache oder die Einstellungen des Launchers änderst, steht das Fenster nicht mehr still, während die Änderung gespeichert wird.

## [2.4.5] - 2026-09-15

Ein Pack, das zurückgefallen ist, holt sich beim Klick auf Spielen selbst wieder ein. Bisher bemerkte der Launcher, dass die Dateien nicht die des Packs sind, sagte auf dem Bildschirm nichts, hielt die Anmeldung still zurück und startete das Spiel trotzdem, sodass der Server einen ohne jede Erklärung abwies. Hineinzugeraten war leicht: Konnte eine Launcher-Version einige Mods eines Packs nicht installieren und die nächste konnte es, lagen die alten Dateien weiterhin da. Jetzt wird das Fehlende zuerst geladen. Ist der Spiegel nicht erreichbar, läuft der Start genau so ab wie zuvor.

Große Mods von CurseForge lassen sich wieder installieren. Alles über etwa 24 MB wird in Teilen geladen, und der Edge-Server von CurseForge beantwortet die Anfrage nach einem Teil mit "nicht gefunden", während er dieselbe Datei am Stück jedem aushändigt. Der Launcher las das als "die Datei ist weg". Eine einzige 24-MB-Bibliothek reichte, damit ein ganzes Pack ungeprüft blieb und der Server es abwies.

Mods, die bisher der Spiegelserver selbst verteilt hat, kommen jetzt direkt von dort, wo ihre Autoren sie veröffentlichen. Am Installieren eines Packs ändert sich nichts: die Dateien kommen wie bisher an und werden wie bisher geprüft, und der Launcher zeigt an, welche davon von GitHub stammen.

Eine optionale Mod ein- oder auszuschalten macht keine Paketaktualisierung mehr still rückgängig, die fertig wurde, während die Liste offen war. Und eine abgeschaltete Mod bleibt nicht mehr trotzdem geladen, wenn ihre Datei gerade festgehalten wurde: der Launcher versucht es nach den Downloads erneut und sagt Bescheid, wenn es weiterhin nicht ging.

Ein Pack auf einen früheren Stand zurückzusetzen stellt auch die Liste dessen wieder her, was hineingehört, nicht nur die Dateien. Ohne sie konnte das Pack beim nächsten Start seine eigenen Mods verlieren. Diese Liste geht jetzt auch bei einem Absturz oder Stromausfall mitten im Schreiben nicht mehr verloren.

Konnte ein Prüfen und Reparieren nicht zu Ende gebracht werden, sagt es das, statt dieselbe grüne Zeile wie ein sauberer Durchlauf zu zeigen, und nennt die Dateien, die es nicht laden konnte.

## [2.4.4] - 2026-09-15

Pakete, deren Mods auf CurseForge liegen, werden wieder vollständig installiert. Der Launcher konnte von Modrinth und vom Spiegel laden, eine auf CurseForge veröffentlichte Mod ließ er stillschweigend aus. Das Paket galt danach als verändert, die Anmeldung blieb aus und der Server ließ niemanden herein, ohne dass auf dem Bildschirm ein Grund stand. Diese Mods werden jetzt wie alle anderen geladen, und ein CurseForge-Schlüssel ist dafür nicht nötig: den Link löst der Spiegel im Voraus auf.

Eine Mod, deren Autor die Weitergabe durch Dritte untersagt hat, wird gesondert behandelt. Sie lässt sich nirgends herunterladen, und der Launcher sagt das nun auch so, statt veraltet zu wirken, denn ein Update würde hier nichts ändern.

Das Prüfen und Reparieren eines Pakets benennt, was sich nicht laden ließ, statt das Paket für vollständig zu erklären. Und wer eine solche Mod selbst abgelegt hat, dem wird sie angerechnet: eine Datei, die dem entspricht, was das Paket beschreibt, darf von Ihnen stammen.

Ein Paket, dessen Liste einen für diese Version unverständlichen Eintrag enthält, wird bis auf diesen Eintrag vollständig installiert. Zuvor verhinderte ein einzelner solcher Eintrag, dass die Liste überhaupt gelesen wurde.

Die Auswahl optionaler Mods übersteht eine Paketaktualisierung auch bei Mods von CurseForge und wird nicht mehr zurückgesetzt, wenn sich der Dateiname mit der Version ändert.

Mods von CurseForge zeigen ihr Symbol, sofern eines zu finden ist.

## [2.4.3] - 2026-09-12

Packs gelten nicht mehr als verändert, nur weil ihre eigenen Mods Dateien schreiben. Der Launcher beobachtete alles im Mods-Ordner und beobachtet jetzt die beiden Stellen, aus denen das Spiel tatsächlich lädt, sodass der eigene Cache eines Mods oder eine Bibliothek, die es sich selbst auspackt, unangetastet bleibt. Dieselbe Änderung schließt eine Lücke in der Gegenrichtung: Ein Mod, der als einfacher Ordner statt als Jar abgelegt wurde, lud bisher, ohne je hinterfragt zu werden, und wird jetzt gemeldet.

Ein Pack, das seinen eigenen Speicher immer weiter kürzte, bekommt ihn zurück. Der Launcher bemisst den Bedarf aus vorherigen Sitzungen, und ein Start, der in den ersten Sekunden starb, zählte wie jeder andere, sodass eine Reihe fehlgeschlagener Starts den Wert bis auf seine Untergrenze trieb und dort ließ. Jetzt zählt nur eine Sitzung, die gedauert hat, und der Wert kann wieder steigen.

## [2.4.2] - 2026-09-12

Packs auf 1.7.10 beenden ihre eigene Sitzung nicht mehr Sekunden nach dem Start. Zwei Mods legen während des Startens eine Jar neben die anderen: IndustrialCraft 2 packt eine Bibliothek aus, die es in sich trägt, und CodeChickenCore verschiebt Mods, die das Pack ohnehin schon hatte, in einen eigenen Ordner. Beides sah aus, als hätte jemand das Pack verändert. Der Launcher erkennt jetzt eine Datei, die eine der Jars des Packs in sich trug, und eine Datei, die selbst ein Mod des Packs ist und nur verschoben wurde, geprüft am Inhalt statt am Namen, sodass eine unter einem vertrauten Namen ausgetauschte Datei weiterhin auffällt.

## [2.4.1] - 2026-09-12

Japanisch kommt als Oberflächensprache hinzu, als experimentell markiert. Mitgeliefert wird eine Schrift, die es zeichnen kann, sodass japanischer, chinesischer und koreanischer Text aus dem eigenen Bestand des Launchers kommt und nicht davon abhängt, was auf dem System installiert ist. Das gilt auch für Titel- und Pack-Namen, in welcher Sprache die Oberfläche auch läuft.

Die meiste Arbeit ging in die Musik. Statt einer Form gibt es jetzt vier Player: einer vom Cover geführt, einer der die Farbe der Karte vom Cover nimmt, einer ganz ohne Bild mit der Zeit als Hauptsache, und einer, bei dem sich die Karte selbst füllt, während der Titel läuft. Mehrere Dateien lassen sich auf einmal wählen und reihen sich in eine Warteschlange, vor und zurück springen funktioniert, ebenso das Wiederholen eines Titels oder der ganzen Schlange. Die Lautstärke bleibt zwischen den Sitzungen erhalten statt bei jedem Start wieder auf voll zu springen.

Menüs und Auswahllisten gehen aus dem Element auf, das angeklickt wurde, statt daneben zu erscheinen, bleiben am Bildschirmrand im Fenster und scrollen, statt unten hinauszulaufen. Schaltflächen ohne Beschriftung sagen beim Überfahren, was sie tun: vorher konnten das vier Stellen im ganzen Launcher. Der Lautstärkeregler sieht wieder aus wie ein Regler und nicht wie ein Balken mit einer Lücke.

Die Nachrichtenleiste kann einen zweiten Kanal zeigen: eine Auswahl, die mitgeliefert wird und nichts zu konfigurieren verlangt, oder jede RSS- oder Atom-Adresse aus den Einstellungen. Zeilen dieses Kanals sind nur Text. Sie öffnen nichts und laden keine Bilder, der ganze Kanal kostet also eine Anfrage an die eine Adresse, die du angegeben hast.

Ein untätiger Launcher gibt Speicher an das System zurück, von etwa 610 MB auf etwa 375 MB, ohne dass eine Obergrenze gesenkt wird, sodass für schwere Momente genauso viel Platz bleibt.

Packs mit einem Mod, der weitere Jars in sich trägt, Scalar darunter, verlieren diese Dateien nicht mehr: bisher wurden sie gelöscht und die Sitzung wenige Sekunden nach dem Start beendet.

Der Windows-Installer baut wieder. Die Startseite mit der Bibliothek zuerst entfällt: die Bibliothek war ohnehin einen Klick entfernt in der Seitenleiste, also war es ein zweiter Weg zum selben Bildschirm.

## [2.4.0] - 2026-09-05

2.4.0 ist das, worauf die Previews und Betas dieser Reihe hingearbeitet haben. Das meiste betrifft die Oberfläche: woraus eine Fläche besteht, ob die Zahl, die du einstellst, beim Pixel ankommt, und ob der Launcher aus dem Weg geht, sobald das Spiel läuft. Der Rest ist eine Liste von Dingen, die still nicht funktionierten, und einige davon konnten dich ein Konto, eine Sitzung oder etwas Getipptes kosten.

### Highlights
- **Dein Layout wird einmalig zurückgesetzt**. Eine Fläche wird jetzt über Zahlen beschrieben, die du setzen kannst, statt über Voreinstellungsnamen, die je drei Werte gleichzeitig bewegten. Die alten Beschreibungen lassen sich nicht ehrlich als die neuen lesen, also kehrt die Anordnung zu der zurück, die der Launcher mitbringt. Deine alte Datei bleibt unberührt auf der Platte liegen.
- **Die Darstellungsregler tun, was sie sagen**. Der Deckkraft-Regler bewegte vorher gar nichts: im dunklen Design zeichnete jede Fläche mit einem festen Wert, im hellen verweigerte sie Transparenz völlig. Die Unschärfe verwischt jetzt das, was wirklich hinter einer Fläche liegt, statt einer Kopie des Hintergrundbildes, eine Fläche malt kein hartes Quadrat mehr hinter ihre eigenen runden Ecken, und ihre Form kann ein Squircle, ein Stern oder ein Vieleck sein.
- **Ein Konto mit Zwei-Faktor-Anmeldung wird nicht mehr aus dem Spiel geworfen**. Das Öffnen des Launchers meldete dich erneut an, und SmartyCraft beendet bei jeder Anmeldung die vorherige Sitzung, also flog man Sekunden später mit einem Namensfehler aus dem laufenden Spiel, ohne dass irgendetwas auf dem Bildschirm die beiden verband.
- **Widgets kannst du selbst hinzufügen, ohne auf uns zu warten**. Ein Widget-Modul ist eine `.jar`, die du in den Ordner widgets legst. Der Launcher findet sie beim Start, es gibt keinen Installationsschritt, keine Registry und keinen Store, bei dem etwas eingereicht wird. Nichts läuft in einer Sandbox, behandle ein Modul also wie einen Spiel-Mod und nimm solche, deren Quelltext du sehen kannst.
- **Der Katalog zeigt mehr als seine erste Seite, und eine Pack-Seite liest sich wie eine**. Der Katalog fragte eine Seite ab und nie die nächste, und eine einzige abgelehnte Anfrage beendete die Liste bis zum Neustart des Launchers. Beschreibungen wurden als eine Spalte flachen Textes gezeichnet, jedes Bild auf die volle Breite gestreckt, ein sechzig Pixel grosses Abzeichen kam also bannergross heraus. Überschriften, Tabellen, Zitate und Klappelemente sehen jetzt aus wie das, was sie sind, Screenshots haben eine eigene Galerie, und eine Beschreibung kann den Launcher nicht mehr aufhängen oder seinen Speicher erschöpfen, was sie konnte, und zwar aus Text, den das Pack selbst liefert.
- **Der Launcher geht aus dem Weg, egal wie du gestartet hast**. Das Ausblenden nach dem Start funktionierte nur vom klassischen Dashboard aus. Ein Pack aus der Bibliothek, von seiner eigenen Seite, nach einer Code-Abfrage oder nach einem Offline-Versuch ließ das Fenster vor dem Spiel stehen.
- **Das Fenster öffnet sofort in voller Größe**. Früher öffnete es klein und wurde erst nach dem bereits gezeichneten ersten Bild vergrößert, was rund zwei Sekunden Weiss um eine korrekt gezeichnete Ecke zeigte.
- **Ein Update zu installieren sieht nicht mehr wie ein Absturz aus**. Der Launcher blieb während des gesamten Austauschs auf dem Bildschirm, ohne noch zu zeichnen, und schrieb unter Linux dafür zwei vollständige Kopien seiner selbst. Jetzt geht das Fenster zuerst, und die Installation ist eine Umbenennung.
- **Die Update-Hinweise kommen in deiner Sprache**. Im Update-Dialog war alles übersetzt außer dem Einzigen, wofür man ihn öffnet. Die russischen und deutschen Änderungslisten gab es, und gelesen wurden sie von gar nichts. Sie sind jetzt ein eigenes Dokument, für dich geschrieben statt aus dem Entwicklerprotokoll geschnitten, und eine Korrektur braucht keine neue Version.
- **Mehr als drei Neuigkeiten, und schon vor der Anmeldung**. Die Leiste las aus einer Antwort, die drei trägt und immer trug, ein Widget mit Wunsch nach zwanzig zeigte also drei. Jetzt wird das Archiv der Website gelesen, seitenweise beim Scrollen. Weder die Neuigkeiten noch die Serverliste brauchen ein Konto, beide blieben aber bis zur Anmeldung leer, weil das Zertifikat des Servers nur im Anmeldeformular angenommen werden konnte.
- **Ein laufendes Pack fragt, bevor seine Dateien überschrieben werden**. Update, Versionswechsel, Rückstufung und Reparatur überschreiben Mods und Konfigurationen, die das laufende Spiel bereits geöffnet hat, und keines davon sah nach, ob es lief. Sie fragen jetzt und machen weiter, wenn du es sagst, denn du hast vielleicht einen Grund, den der Launcher nicht sehen kann.
- **Ein gewählter älterer Build wird auch installiert**. Die Versionsauswahl merkte sich den gewählten Build und lud den neuesten herunter, auf der Platte lag also nie das, was der Launcher zu haben glaubte.
- **Nichts nimmt dir mehr still etwas weg**. Das Zurücksetzen der Anpassung im Wiederherstellungsmodus löschte die Notizen und Checklisten, die du in Widgets getippt hattest, und fragte vorher nichts. Ein Launcher, der bei gesperrtem System-Schlüsselbund startete, löschte dein gespeichertes Konto endgültig. Ein Mod, dessen Download fehlschlug, meldete sich als installiert. Und ein Pack-Update gab seine eigene Kopie einer Datei zurück, die es nie geändert hatte, über deine Bearbeitung hinweg, so nahm ein Pack mit Serverliste deine Serverliste mit.
- **Deine Sitzung landet nicht im Log**. Eine Antwort, die der Launcher nicht lesen konnte, wurde mitsamt deiner uid und deinem Sitzungs-Token ins Log geschrieben und von dort in jedes Diagnosepaket, das du an den Support geschickt hast.

## [2.4.0-beta5] - 2026-08-05

2.4.0-beta5 ist ein kritisches Release. Es behebt Pruefungen, die nicht liefen, und Reparaturen, die nicht stattfanden. Der Schutz fuer die Einstellungen eines Mods traf auf die JAR-Datei des Mods selbst, weshalb die am haeufigsten installierten Mods nie aktualisiert, beim Versionswechsel eines Packs nie entfernt und bei beschaedigtem Archiv nie repariert wurden. Ein Pack mit modernem Loader waehlte die zu lesende Versionsdatei nach der Reihenfolge des Verzeichnisses. Der Launcher-Hash liess sich von einer einzigen Fehlerseite vergiften und blieb es ueber Neustarts hinweg. Der JVM-Argument-Baukasten konnte einen Satz erzeugen, mit dem die JVM nicht startet. Das Beenden gab nach einem Signal auf, das ein haengendes Spiel ignoriert.

### Highlights
- **Geschuetzte Mods werden wieder aktualisiert.** JEI, JourneyMap, VoxelMap und die Xaero-Karten galten als unantastbare Konfiguration, sodass ein Pack-Update sie nie ersetzte und eine beschaedigte JAR nie repariert wurde. Sie sind wieder gewoehnlicher Pack-Inhalt; die Konfigurationsverzeichnisse, fuer die der Schutz gedacht war, bleiben geschuetzt.
- **Packs mit modernen Loadern starten zuverlaessig.** Forge und NeoForge waehlten eine von zwei Versionsdateien nach der Reihenfolge des Dateisystems, und die falsche Wahl liess den Start mit einer Meldung ueber eine nie angeforderte Bibliothek scheitern.
- **Der JVM-Argument-Baukasten erzeugt einen startbaren Satz.** Ein Wechsel des Garbage Collectors und zweimal Anwenden konnte Argumente erzeugen, die die JVM rundweg ablehnt; sichtbar wurde davon nur ein Exit-Code.
- **Beenden beendet.** Bisher ging ein hoefliches Signal hinaus und mehr nicht; ein Spiel, das es ignoriert, wird nun samt seiner Kindprozesse hart beendet.
- **Nichts geht verloren.** Ein abgebrochener Schreibvorgang konnte die gesamte Skin-Bibliothek loeschen, und ein kyrillisch benanntes Preset ueberschrieb das zuvor gespeicherte.

## [2.4.0-beta4] - 2026-08-03

2.4.0-beta4 schließt die Wege, auf denen Code in einen Start gelangen konnte, den das Pack nie benannt hat. Ein installiertes Pack wird an seinen eigenen Bytes gemessen statt an seinen Dateinamen, die Prüfung wird unmittelbar vor dem Start noch einmal gestellt, und der Launcher trägt nichts mehr in den Prozess, was ihm nebenbei zugereicht wurde: seine Umgebung, die Argumente aus den Pack-Einstellungen, die nativen Bibliotheken in der Instanz und den Interpreter, den er ausführen soll. Die SmartyCraft-Serverliste gilt ab diesem Release als veraltet.

### Highlights
- **Ein Pack startet als das Pack, nach Inhalt.** Installierte Mods werden gegen die Bytes geprüft, die das Pack deklariert hat, nicht gegen ihre Dateinamen; eine unter einem bekannten Namen ausgetauschte Datei kommt nicht mehr durch.
- **Die Prüfung läuft beim Start erneut.** Sie lief bisher vor der Anmeldung, Minuten bevor der Prozess überhaupt existierte; ein dazwischen verändertes Pack wird jetzt bemerkt.
- **Nichts fährt nebenbei mit.** Einstellungen, die auf fremden Code zeigen, aus der Desktop-Sitzung geerbte Variablen und eine Laufzeitumgebung, die kein echtes Programm ist, werden bei einem Start mit Serveranmeldung abgewiesen.
- **Ein verändertes Pack sagt es.** Der Start bricht mit einer Meldung ab, statt ein Spiel zu starten, das dem Server ohnehin nicht beitreten kann.
- **Die SmartyCraft-Serverliste läuft aus.** In diesem Release gilt sie als veraltet, in 2.5.0 verschwindet sie -- an ihre Stelle treten Packs.

## [2.4.0-beta3] - 2026-08-02

2.4.0-beta3 macht Konten mit Zwei-Faktor-Schutz spielbar und schließt die Wege, auf denen ein Mod ungebeten in ein Pack gelangt. Die Anmeldung mit einem Code funktioniert durchgehend: Der Code wird einmal beim Druck auf Spielen abgefragt, und das Spiel startet auf einer Sitzung, die für genau diesen Start ausgestellt wurde. Auf der Inhaltsseite wird ein Pack vor jedem Start an seine eigene Dateiliste gehalten, Dateien, die sich nicht löschen lassen, gelten als das Hindernis, das sie sind, und der Durchgang berührt nur, was ein Loader tatsächlich ausführt -- Caches, Konfigurationen und die Buchführung des Launchers bleiben unangetastet.

### Highlights
- **Konten mit Zwei-Faktor-Schutz können spielen.** Die Anmeldung per Code funktioniert und wird einmal pro Start abgefragt statt immer wieder. Jede Hintergrundanmeldung, die die eben bestätigte Sitzung unbemerkt entwertet hat, ist entfernt.
- **Ein Pack startet als das Pack.** Von Hand hinzugefügte JARs werden vor dem Start entfernt, und eine Datei, die sich nicht entfernen lässt, führt zu einem Start ohne Anmeldung, statt so zu tun, als wäre alles in Ordnung.
- **Nur Mods werden aufgeräumt.** Mod-Caches, Konfigurationen und Reste werden nicht mehr mitgelöscht -- zuvor konnte ein Start den Cache umgeschriebener JARs eines Loaders leeren und einen vollständigen Neuaufbau kosten.
- **Packs installieren wieder, wo eine Plattformbibliothek fehlt.** Ein Pack, dessen Loader eine nur für macOS gedachte Bibliothek auflistet, scheitert unter Windows und Linux nicht mehr an der Installation.

## [2.4.0-beta2] - 2026-08-02

2.4.0-beta2 schließt die Lücke zwischen dem, was ein Pack zu sein behauptet, und dem, was tatsächlich startet. Eine Instanz wird vor jedem Start an die Liste der Dateien gehalten, aus denen das Pack besteht, nicht nur beim Synchronisieren; eine zwischen zwei Synchronisationen von Hand hinzugefügte JAR fährt nicht mehr mit. Ein Start trägt außerdem nur eine Sitzung, die er sich verdient hat: offline, eine ungeprüfte Instanz und eine fehlgeschlagene Auffrischung starten das Spiel ohne Token. Daneben meldet eine fehlgeschlagene Auffrischung vor dem Start das endlich selbst, statt als "Failed to verify username" aus Minecraft heraus aufzutauchen, und die mitgelieferte Laufzeitumgebung meldet nicht mehr bei jedem Start einen nicht passenden Klassenarchiv-Stand.

### Highlights
- **Ein Pack startet als das Pack.** Dateien, die in `mods/` eines installierten Packs gelegt wurden, werden vor dem Start entfernt, und der Launcher benennt, was er entfernt hat. Es lädt nur, was das Pack selbst deklariert.
- **Der Token bleibt aus Starts heraus, die ihn nicht verdient haben.** Ein Offline-Start, eine Instanz, für die der Launcher nicht einstehen kann, und ein Start, der den Anmeldeserver nicht erreicht hat, starten das Spiel ohne Sitzungstoken.
- **Der Launcher sagt, wenn die Sitzung veraltet ist.** Statt dass das Spiel den Serverbeitritt mit "Failed to verify username" verweigert, sagt der Launcher vorab, dass er die Sitzung nicht auffrischen konnte und was dagegen hilft.
- **Ein ruhigerer, leichterer Start.** Die mitgelieferte Laufzeitumgebung druckt nicht mehr bei jedem Start Klassenarchiv-Fehler, und ein nach einem Update veraltetes Archiv deaktiviert die Klassenteilung nicht mehr stillschweigend.

## [2.4.0-beta] - 2026-07-30

2.4.0-beta setzt die Vorschau fort und baut neu, was der Launcher mit dem Netzwerk tut. Jede Datei, die er auf die Platte holt -- eine Laufzeitumgebung, ein JDK, ein Pack, eine Mod, ein Loader-Installer, sein eigenes Update -- läuft jetzt über eine einzige Transfer-Engine, die erneut versucht, dort weitermacht, wo die Verbindung abriss, und auf einen Mirror ausweicht; eine geprüfte Datei behält eine Blockkarte, sodass ein beschädigtes Pack über seine beschädigten Blöcke repariert statt neu geladen wird. Die Builds eines Packs bekommen einen eigenen Bildschirm mit Änderungen je Build, Wechsel und Rückrollen, und Pack-Updates melden sich selbst im Benachrichtigungszentrum. Nightly-Builds und ein Vorabversionen-Schalter ersetzen das Update-Manager-Fenster. Ein Härtungs-Durchgang hält Sitzungs-Tokens aus Logs und Diagnosepaketen heraus, begrenzt eine akzeptierte Zertifikatsausnahme auf den Host, für den sie erteilt wurde, und beschränkt jeden Pfad und jedes Archiv, das ein Server-Dokument wählen darf. ProGuard ist weg, und das Linux-AppImage sinkt auf ~74 MB.

### Highlights
- **Dies ist eine Beta**. Sie trägt alles seit der 2.4.0-Vorschau -- melde Kaputtes bitte weiterhin im Issue-Tracker.
- **Downloads, die eine schlechte Verbindung überstehen**. Jeder Download wiederholt jetzt und macht dort weiter, wo er stehenblieb, statt neu zu beginnen, große Dateien werden in parallel geholten Blöcken übertragen, und es gibt einen Wechsel auf einen anderen Mirror -- ein Abbruch mitten in einer 200-MB-Laufzeitumgebung oder einem 300-MB-Resourcepack kostet Sekunden, nicht den ganzen Transfer.
- **Ein Pack reparieren, statt es neu zu laden**. Die Pack-Einstellungen bekommen Prüfen und Reparieren: geprüft wird gegen den Build, an den das Pack gebunden ist, und geholt werden nur die beschädigten Teile der beschädigten Dateien. Deine eigenen Jars, deine abgeschalteten optionalen Mods und deine bearbeiteten Configs bleiben unangetastet.
- **Jeder Build eines Packs, mit seinen Änderungen**. Ein Versionsbildschirm listet die vorgehaltenen Builds des Mirrors und zeigt, was jeder hinzufügt, aktualisiert und entfernt -- so wechselst du auf einen bestimmten Build oder rollst zurück, mit der Änderung vor Augen.
- **Updates melden sich selbst**. Ein neuer Pack-Build löst eine Benachrichtigung aus, und die Bibliothekskarte trägt eine anklickbare Update-Pille, statt dass ein Update still oder gar nicht passiert.
- **SmartyCraft-Server auf modernem Minecraft**. Der Beitritt zum Server eines SC-gebundenen Packs auf einer modernen Version funktioniert, und die Skins anderer Spieler werden geladen, statt auf den Standard zurückzufallen.
- **Ein leichterer Launcher**. Das Linux-AppImage sinkt von ~95,6 MB auf ~74 MB, ein eigenes Hintergrundbild wird in der Größe deines Displays zwischengespeichert statt bei jedem Start in voller Auflösung dekodiert, und der Inhalte-Tab knackt nicht mehr bei jedem Öffnen alle Jars neu.
- **Dein Sitzungs-Token bleibt aus den Logs heraus**. Es erreicht `game.log` nicht mehr, der Absturzbericht und das Diagnosepaket werden schon beim Schreiben bereinigt, und die Anmeldedatei wird nur für dich lesbar angelegt.

## [2.4.0-preview] - 2026-07-14

2.4.0 öffnet den Launcher zur weiteren Mod-Welt. Ein neuer Browse-Tab sucht und installiert Modrinth-Modpacks, importiert eine `.mrpack`, ein CurseForge-Zip oder eine Instanz aus einem anderen Launcher und baut ein Pack von Grund auf; ein Kleiderschrank verwaltet Skins und Umhänge über einer überarbeiteten 3D-Figur; der Launcher kann dem Farbschema des Desktops folgen; und ein Boot-Screen plus ein Wiederherstellungsmodus tragen einen Start, der schiefgeht. Darunter zieht die gesamte Oberfläche auf ein einziges Designsystem um, die Start-Engine teilt sich in GUI-freie Module mit einer nativen CLI, und der Build wechselt auf Java 26.

### Highlights
- **Dies ist eine Vorschau**. 2.4.0 ist ein großes, schnelllebiges Release, das früh als Vorschau erscheint -- rechne mit rauen Kanten und melde bitte alles Kaputte im Issue-Tracker.
- **Modpacks entdecken und installieren**. Ein neuer Browse-Tab durchsucht Modrinths Modpacks, zeigt ihre Beschreibungen im Launcher und installiert eines mit einem Klick -- und du kannst eine `.mrpack` oder ein CurseForge-Zip importieren oder ein leeres Pack von Grund auf anlegen.
- **Ein Kleiderschrank für deine Skins**. Ein neuer Kleiderschrank hält deine Skins als kleine 3D-Figuren, wendet einen auf SmartyCraft an, wählt einen Umhang oder startet vom Standardsatz des Spiels -- der Look deiner Figur an einem Ort.
- **Der Launcher folgt deinem Desktop**. Er kann das Hell-/Dunkel-Schema deines Systems selbst übernehmen und sein Thema an die Helligkeit des Hintergrunds anpassen, mit einem neuen Erscheinungsbild-Studio für Hintergrund- und Aussehens-Regler.
- **Ein Boot-Screen und ein Wiederherstellungsmodus**. Ein schneller Boot-Screen erscheint beim Start; wenn etwas schiefgeht, halte Shift (oder übergib `--recovery`), um einen fehlerhaften Teil abzuschalten oder zurückzusetzen -- ohne Neuinstallation.
- **Eine konsistente Oberfläche**. Die ganze UI zog auf ein einziges Designsystem um -- Flächen, Schaltflächen, Menüs und Einstellungsbereiche teilen dieselben Formen, Abstände und Icons und bleiben mit oder ohne Hintergrundbild lesbar.
- **Packs zeigen, was sie tun**. Eine Pack-Karte trägt jetzt einen Live-Startzustand (Vorbereiten / Herunterladen / Läuft), und ein Teil-Import nennt die Mods, die noch einen manuellen Download brauchen, statt wie ein leeres Pack zu wirken.

## [2.3.4] - 2026-06-15

Das Anpassungs-Release, konsolidiert. 2.3.4 macht die gesamte Oberfläche bearbeitbar -- und bearbeitbare Flächen tragen jetzt ihre eigenen Einstellungen --, baut das Profil um einen lebendigen 3D-Render deines Skins neu auf, bringt einen Update-Manager mit Kanälen und Rückrollen, gibt Benachrichtigungen ein festes Zuhause in der App und auf dem Desktop, lehrt die Oberfläche, in schmale Fenster zu passen, und bündelt den eigenen Schriftsatz des Launchers. Darunter: SmartyCraft-Modpacks treten ihren Servern bei, ohne etwas von SmartyCraft mitzuliefern, ein installiertes Modpack startet offline neu, der Speicher bemisst sich selbst, und ein tiefer Robustheits-Durchgang verhindert, dass eine kaputte Datei oder ein verirrtes Widget den Launcher umwirft. Es fasst die Linie 2.3.4-beta .. beta5 und alles seither zusammen.

### Highlights
- **Mach den Launcher zu deinem**. Strg+E zum Bearbeiten. Ziehe, skaliere, restyle und platziere jedes Widget frei -- auf der Startseite, in der Bibliothek, den Seitenleisten und der App-Hülle selbst -- mit Glas-Hintergrund je Widget und Speichern / Laden / Export von Layout-Presets. Auch Flächen haben jetzt eigene Einstellungen -- der Auswahlstil der linken Leiste liegt in ihrem Editor-Panel, nicht in einem globalen Menü.
- **Dein Skin in 3D**. Das Profil führt mit einem lebendigen, drehbaren 3D-Render deines Skins, von Grund auf ohne Abhängigkeit gezeichnet, und die Anmeldung liegt im Profil und ist auch abgemeldet erreichbar.
- **Ein Update-Manager mit Kanälen**. Das "i" neben der Version öffnet einen Manager: Release / Beta / Alpha (dazu Dev / Git aus dem Quellcode), aktualisieren oder zurückrollen, eine Desktop-Verknüpfung installieren. Der Info-Bildschirm prüft zudem selbst alle paar Minuten.
- **Benachrichtigungen, die bleiben**. Ein platzierbares Nachrichtenverlauf-Widget gruppiert Wiederholungen, wird zum Verwerfen gewischt und per "Nicht stören" stummgeschaltet -- und neu schickt der Launcher eine echte Desktop-Benachrichtigung, wenn er in den Tray rutscht, damit das nicht wie ein Absturz wirkt.
- **Der Launcher passt in schmale Fenster**. Leisten klappen per Wisch ein, die Serverliste blättert in Pillen, und der Info-Bildschirm stapelt seine Spalten, statt sie abzuschneiden.
- **SmartyCraft-Modpacks treten ihren Servern bei**. Ein Modpack aus dem Mirror, das auf einen SmartyCraft-Server ausgerichtet ist, verbindet sich und tritt bei, die Skins anderer Spieler werden geladen -- ohne dass etwas von SmartyCraft mitgeliefert wird.
- **Offline-Neustart**. Ein installiertes Modpack startet ohne Netzwerk; ein warmer Neustart sendet keine einzige Anfrage.
- **Adaptiver Speicher**. Eine nicht festgepinnte Instanz bemisst ihren Heap aus deinem echten RAM und verfeinert ihn über ein paar Sitzungen; pinne einen Wert, um das abzuschalten.
- **Der eigene Schriftsatz des Launchers**. Google Sans Flex und JetBrains Mono sind in die App eingebettet, sodass die Oberfläche auf jeder Maschine gleich aussieht, statt die System-Schriften zu leihen.
- **Ein Launcher, der nicht umkippt**. Eine kaputte Welt- oder Server-Datei, ein Widget mit verschwundenem Typ oder eine abgestürzte Fläche legen den Launcher nicht mehr lahm.

## [2.3.4-beta5] - 2026-06-09

Ein Profil-und-Updates-Release. Das Profil ist um einen lebendigen
3D-Render deines Skins herum neu aufgebaut, die Anmeldung ist ins Profil
gewandert und auch abgemeldet erreichbar. Ein neuer Update-Manager bringt
Release-Kanäle, das Zurückrollen auf eine frühere Version, die
Installation einer Desktop-Verknüpfung und -- für Entwickler -- das Bauen
des Launchers aus dem Quellcode.

### Highlights
- **Dein Skin in 3D**. Der Konto-Tab im Profil führt jetzt mit einem lebendigen, drehbaren 3D-Render deines Skins, von Grund auf ohne zusätzliche Abhängigkeit gezeichnet.
- **Anmeldung aus dem Profil**. Das Login-Formular liegt im Profil und ist auch abgemeldet erreichbar; das beengte Login in der rechten Leiste ist weg.
- **Ein Update-Manager mit Kanälen**. Das "i" neben der Version öffnet einen Manager: Kanal wählen (Release / Beta / Alpha, dazu Dev / Git aus dem Quellcode), auf eine neuere Version aktualisieren oder zurückrollen, und eine Desktop-Verknüpfung installieren.
- **Update-Prüfung im Hintergrund**. Der Info-Bildschirm prüft selbst alle paar Minuten auf Updates und färbt die laufende Version nach ihrem Kanal.
- **Eine kaputte Welt- oder Server-Datei stürzt den Launcher nicht mehr ab**. Eine fehlerhafte NBT-Länge legte beim Scan den ganzen Launcher lahm.

## [2.3.4-beta4] - 2026-06-07

Das SmartyCraft-Modpack-Release. Ein Modpack, das auf einen
SmartyCraft-Server ausgerichtet ist, verbindet sich jetzt und tritt dem
Server bei (inklusive der Skins anderer Spieler), ohne dass irgendetwas
von SmartyCraft mitgeliefert wird. Dazu: Offline-Neustart eines
installierten Modpacks, abhängigkeitsbewusste optionale Mods, eine
Konsole, die unter einer Logflut nicht mehr einfriert, und Korrekturen
am adaptiven Speicher.

### Highlights
- **SmartyCraft-Modpacks treten ihren Servern bei**. Ein Modpack aus dem
  Mirror, das auf einen SmartyCraft-Server ausgerichtet ist, verbindet sich
  jetzt und tritt bei, und die Skins anderer Spieler werden geladen.
- **Offline-Neustart**. Ein bereits installiertes Modpack startet ohne
  Netzwerk; ein warmer Neustart sendet keine einzige Netzwerkanfrage.
- **Optionale Mods ziehen ihre Abhängigkeiten nach**. Das Aktivieren eines
  optionalen Mods aktiviert auch die benötigten Bibliotheken, und das
  Umschalten eines Mods innerhalb einer austauschbaren Gruppe (z. B. eines
  Rezept-Browsers) deaktiviert den anderen.
- **Eine Konsole, die mithält**. Eine Logflut beim Laden der Mods friert das
  Launcher-Fenster nicht mehr ein und bringt es nicht mehr zum Absturz.
- **Adaptiver Speicher erkennt den echten RAM**. Der installierte Build erkennt
  jetzt den RAM des Rechners korrekt, und die adaptive Dimensionierung
  funktioniert unter ZGC und Shenandoah.

### Hinzugefügt
- SmartyCraft-Beitritt über einen Agenten: Für ein Modpack, das an einen
  SmartyCraft-Server gebunden ist, hängt der Launcher einen abhängigkeitsfreien
  `-javaagent` an, der authlib beim Laden der Klassen auf SmartyCraft umleitet
  (die join-, session- und profile-Aufrufe sowie die Textur-Domain-Whitelist)
  und die unsignierten Skins anderer Spieler lädt. Zwei Schalter unter
  Einstellungen -> Smarty: "Netzwerk-Agent" (an) und der ältere
  authlib-Bibliothekstausch (aus, als Rückfalloption behalten).
- Offline-Warmstart: Versions-Metadaten und ein passender Asset-Index werden
  von der Festplatte wiederverwendet, sodass ein installiertes Modpack ohne
  Netzwerkanfragen neu startet; eine fehlende oder geänderte Datei wird
  trotzdem einzeln geladen.
- Abhängigkeitsbewusstes Umschalten optionaler Mods: Das Aktivieren eines Mods
  aktiviert die von ihm benötigten Bibliotheken; Mods derselben Rolle bleiben
  gegenseitig ausschließend.
- Periodisches Schreiben der Profiler-Metriken: Die Sitzungsmetriken werden
  alle 30 Sekunden geschrieben, sodass ein harter Exit (ein `Runtime.halt`
  durch einen Mod, ein nativer Absturz) nicht mehr die ganze Sitzung verliert.
- Changelogs auf Russisch und Deutsch (`CHANGELOG_RU.md`, `CHANGELOG_DE.md`),
  ab diesem Release.

### Geändert
- Die Spielkonsole läuft vollständig außerhalb des UI-Threads, von der Aufnahme
  bis zum Rendern, sodass eine Logflut das Fenster nicht mehr blockieren oder
  zum Absturz bringen kann.
- Die adaptive Heap-Dimensionierung erkennt das Live-Set unter ZGC und
  Shenandoah, nicht nur unter G1 / Parallel / CMS / Serial.
- Die Auth-Host-Umleitung eines Modpacks richtet sich jetzt nach der Herkunft
  des Modpacks: Nur SmartyCraft- und Mirror-Modpacks werden umgeleitet;
  Modrinth-, lokale und eigene Modpacks behalten die Standard-Hosts.
- Der SmartyCraft-Skin-Patch schreibt eine Zeile ins Log, wenn ein geändertes
  `getTextures` nicht mehr gepatcht werden kann, statt die Skins anderer
  Spieler still zu verlieren.

### Behoben
- Der adaptive Speicher liest den echten Host-RAM im installierten Build (zuvor
  fiel er auf der gepackten Laufzeit auf feste 16 GB zurück und dimensionierte
  den Heap falsch).
