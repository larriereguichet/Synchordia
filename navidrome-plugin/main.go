// The chordpro plugin hands Navidrome the ChordPro sheet beside a track, with its lyrics, so that
// Synchordia gets both through getLyricsBySongId.
//
// Every other client of the server gets the sheet too, as a second lyrics entry, unsynced, its
// language "chordpro": one that lists the entries may offer it. The plugin API gives no other way
// out, no route of its own and no client in the request, and Navidrome caches the answer for all;
// a library whose listeners' client shows it is better kept without .cho files.
package main

import (
	"os"

	"github.com/navidrome/navidrome/plugins/pdk/go/lyrics"
)

func init() {
	lyrics.Register(sidecars{})
}

type sidecars struct{}

// GetLyrics reads the library where Navidrome mounts it for the plugin, /libraries/<id> (the
// mountPoint host.LibraryGetLibrary returns, spared a call per track). Navidrome caches its answer,
// so a sheet added or changed shows within five minutes.
func (sidecars) GetLyrics(req lyrics.GetLyricsRequest) (lyrics.GetLyricsResponse, error) {
	// not an error without a sheet: Navidrome would log it for every such track
	return lyrics.GetLyricsResponse{Lyrics: lyricsWithChords(os.DirFS("/libraries"), req.Track.LibraryID, req.Track.Path)}, nil
}

func main() {}
