package main

import (
	"fmt"
	"io"
	"io/fs"
	"path"
	"strings"

	"github.com/navidrome/navidrome/plugins/pdk/go/lyrics"
)

// ChordProLang marks the entry that carries the chord sheet, apart from the lyrics.
const ChordProLang = "chordpro"

// lyricsSuffixes are the lyrics files looked for beside a track, the synced ones first; Navidrome
// recognises each format from its content.
var lyricsSuffixes = []string{".lrc", ".ttml", ".srt", ".yaml", ".yml", ".txt"}

// maxFileSize is Navidrome's own cap on a lyrics file.
const maxFileSize = 1 << 20

// lyricsWithChords returns, for the track at trackPath in library libraryID of fsys, its lyrics from
// the first file beside it and its ChordPro sheet from its .cho; nothing when it has no sheet, so
// that Navidrome falls back on its own lyrics sources, of which it keeps only the first that answers.
// A track with a sheet but no lyrics file therefore loses the lyrics embedded in it.
func lyricsWithChords(fsys fs.FS, libraryID int32, trackPath string) []lyrics.LyricsText {
	if libraryID == 0 || trackPath == "" {
		return nil // no access to the library
	}
	base := fmt.Sprintf("%d/%s", libraryID, strings.TrimSuffix(trackPath, path.Ext(trackPath)))
	sheet, ok := readSmall(fsys, base+".cho")
	if !ok {
		return nil
	}
	chords := lyrics.LyricsText{Lang: ChordProLang, Text: sheet}
	for _, suffix := range lyricsSuffixes {
		if text, ok := readSmall(fsys, base+suffix); ok {
			return []lyrics.LyricsText{{Text: text}, chords}
		}
	}
	return []lyrics.LyricsText{chords}
}

// readSmall reads a file no larger than maxFileSize.
func readSmall(fsys fs.FS, name string) (string, bool) {
	f, err := fsys.Open(name)
	if err != nil {
		return "", false
	}
	defer f.Close()
	content, err := io.ReadAll(io.LimitReader(f, maxFileSize+1))
	if err != nil || len(content) > maxFileSize {
		return "", false
	}
	return string(content), true
}
