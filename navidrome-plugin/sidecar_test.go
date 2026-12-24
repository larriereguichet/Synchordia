package main

import (
	"reflect"
	"strings"
	"testing"
	"testing/fstest"

	"github.com/navidrome/navidrome/plugins/pdk/go/lyrics"
)

const (
	lrc   = "[00:12.00]Under a paper moon"
	sheet = "{title: A Paper Moon}\n[G]Under a paper moon"
)

func TestLyricsWithChords(t *testing.T) {
	chords := lyrics.LyricsText{Lang: ChordProLang, Text: sheet}
	file := func(text string) *fstest.MapFile { return &fstest.MapFile{Data: []byte(text)} }
	tests := []struct {
		name      string
		fsys      fstest.MapFS
		libraryID int32
		path      string
		want      []lyrics.LyricsText
	}{
		{
			name:      "a track without a sheet gets nothing, so Navidrome falls back",
			fsys:      fstest.MapFS{"1/Artist/Album/01 Song.lrc": file(lrc)},
			libraryID: 1, path: "Artist/Album/01 Song.flac",
		},
		{
			name:      "a track with a sheet gets its lyrics, then its sheet",
			fsys:      fstest.MapFS{"1/Artist/Album/01 Song.lrc": file(lrc), "1/Artist/Album/01 Song.cho": file(sheet)},
			libraryID: 1, path: "Artist/Album/01 Song.flac",
			want: []lyrics.LyricsText{{Text: lrc}, chords},
		},
		{
			name:      "a sheet without synced lyrics beside it is left out, so Navidrome serves the track's own",
			fsys:      fstest.MapFS{"1/Song.txt": file("Under a paper moon"), "1/Song.cho": file(sheet)},
			libraryID: 1, path: "Song.flac",
		},
		{
			name:      "only the track's own sheet counts",
			fsys:      fstest.MapFS{"2/Album/Song.mp3.cho": file("not this one"), "2/Album/Song.cho": file(sheet), "2/Album/Song.ttml": file("<tt/>")},
			libraryID: 2, path: "Album/Song.mp3",
			want: []lyrics.LyricsText{{Text: "<tt/>"}, chords},
		},
		{
			name:      "only the file name loses its extension",
			fsys:      fstest.MapFS{"1/Album 1.5/Song.cho": file(sheet), "1/Album 1.5/Song.lrc": file(lrc)},
			libraryID: 1, path: "Album 1.5/Song.flac",
			want: []lyrics.LyricsText{{Text: lrc}, chords},
		},
		{
			name: "without access to the library nothing is read",
			fsys: fstest.MapFS{"0/Song.cho": file(sheet), "0/Song.lrc": file(lrc)},
			path: "Song.flac",
		},
		{
			name:      "without the track's path nothing is read",
			fsys:      fstest.MapFS{"1/.cho": file(sheet), "1/.lrc": file(lrc)},
			libraryID: 1,
		},
		{
			name:      "a sheet larger than Navidrome's cap on lyrics files is not read",
			fsys:      fstest.MapFS{"1/Song.cho": file(strings.Repeat("x", maxFileSize+1)), "1/Song.lrc": file(lrc)},
			libraryID: 1, path: "Song.flac",
		},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			if got := lyricsWithChords(tt.fsys, tt.libraryID, tt.path); !reflect.DeepEqual(got, tt.want) {
				t.Errorf("got %v, want %v", got, tt.want)
			}
		})
	}
}
