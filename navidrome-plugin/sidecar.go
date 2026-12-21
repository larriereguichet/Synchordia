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

// syncedSuffixes are the synced lyrics files looked for beside a track, named in lowercase as the
// .cho is; Navidrome recognises each format from its content.
var syncedSuffixes = []string{".lrc", ".ttml", ".srt", ".yaml", ".yml"}

// maxFileSize is Navidrome's own cap on a lyrics file.
const maxFileSize = 1 << 20

// lyricsWithChords returns, for the track at trackPath in library libraryID of fsys, its synced lyrics
// from the first file beside it, then its ChordPro sheet from its .cho. It returns nothing when either
// is missing, no chord being timed without synced lyrics: Navidrome, which keeps only the first of
// its lyrics sources that answers, then falls back on its own, the lyrics in the track included.
func lyricsWithChords(fsys fs.FS, libraryID int32, trackPath string) []lyrics.LyricsText {
	if libraryID == 0 || trackPath == "" {
		return nil // no access to the library
	}
	base := fmt.Sprintf("%d/%s", libraryID, strings.TrimSuffix(trackPath, path.Ext(trackPath)))
	sheet, ok := readSmall(fsys, base+".cho")
	if !ok {
		return nil
	}
	for _, suffix := range syncedSuffixes {
		if text, ok := readSmall(fsys, base+suffix); ok {
			return []lyrics.LyricsText{{Text: text}, {Lang: ChordProLang, Text: sheet}}
		}
	}
	return nil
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
