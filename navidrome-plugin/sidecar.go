package main

import (
	"fmt"
	"io/fs"
	"path"

	"github.com/navidrome/navidrome/plugins/pdk/go/lyrics"
)

// ChordProLang marks the entry that carries the chord sheet, apart from the lyrics.
const ChordProLang = "chordpro"

// lyricsSuffixes are the lyrics files looked for beside a track, the synced ones first; Navidrome
// recognises each format from its content.
var lyricsSuffixes = []string{".lrc", ".ttml", ".srt", ".yaml", ".yml", ".txt"}

// lyricsWithChords returns, for the track at trackPath in library libraryID of fsys, its lyrics from
// the first file beside it and its ChordPro sheet from its .cho; nothing when it has no sheet, so
// that Navidrome falls back on its own lyrics sources, of which it keeps only the first that answers.
func lyricsWithChords(fsys fs.FS, libraryID int32, trackPath string) []lyrics.LyricsText {
	if libraryID == 0 || trackPath == "" {
		return nil // no access to the library
	}
	base := fmt.Sprintf("%d/%s", libraryID, trackPath[:len(trackPath)-len(path.Ext(trackPath))])
	sheet, err := fs.ReadFile(fsys, base+".cho")
	if err != nil {
		return nil
	}
	var found []lyrics.LyricsText
	for _, suffix := range lyricsSuffixes {
		if text, err := fs.ReadFile(fsys, base+suffix); err == nil {
			found = append(found, lyrics.LyricsText{Text: string(text)})
			break
		}
	}
	return append(found, lyrics.LyricsText{Lang: ChordProLang, Text: string(sheet)})
}
