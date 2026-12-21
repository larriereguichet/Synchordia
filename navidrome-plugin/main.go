// The chordpro plugin hands Navidrome the ChordPro sheet beside a track, with its lyrics, so that
// Synchordia gets both through getLyricsBySongId.
package main

import (
	"os"

	"github.com/navidrome/navidrome/plugins/pdk/go/lyrics"
)

func init() {
	lyrics.Register(sidecars{})
}

type sidecars struct{}

// GetLyrics reads the library as Navidrome mounts it for the plugin, at /libraries/<id>.
func (sidecars) GetLyrics(req lyrics.GetLyricsRequest) (lyrics.GetLyricsResponse, error) {
	// none without a sheet, not an error, which Navidrome would log for every such track
	return lyrics.GetLyricsResponse{Lyrics: lyricsWithChords(os.DirFS("/libraries"), req.Track.LibraryID, req.Track.Path)}, nil
}

func main() {}
