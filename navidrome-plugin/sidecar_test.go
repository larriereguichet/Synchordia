package main

import (
	"reflect"
	"testing"
	"testing/fstest"

	"github.com/navidrome/navidrome/plugins/pdk/go/lyrics"
)

const (
	lrc   = "[00:12.00]Under a paper moon"
	sheet = "{title: A Paper Moon}\n[G]Under a paper moon"
)

func TestATrackWithoutASheetGetsNothingSoNavidromeFallsBack(t *testing.T) {
	fsys := fstest.MapFS{"1/Artist/Album/01 Song.lrc": {Data: []byte(lrc)}}

	if got := lyricsWithChords(fsys, 1, "Artist/Album/01 Song.flac"); got != nil {
		t.Errorf("got %v, want nothing", got)
	}
}

func TestATrackWithASheetGetsItsLyricsThenItsSheet(t *testing.T) {
	fsys := fstest.MapFS{
		"1/Artist/Album/01 Song.lrc": {Data: []byte(lrc)},
		"1/Artist/Album/01 Song.cho": {Data: []byte(sheet)},
	}

	want := []lyrics.LyricsText{{Text: lrc}, {Lang: ChordProLang, Text: sheet}}
	if got := lyricsWithChords(fsys, 1, "Artist/Album/01 Song.flac"); !reflect.DeepEqual(got, want) {
		t.Errorf("got %v, want %v", got, want)
	}
}

func TestASheetWithoutLyricsBesideItComesAlone(t *testing.T) {
	fsys := fstest.MapFS{"2/Album/Song.mp3.cho": {Data: []byte("nope")}, "2/Album/Song.cho": {Data: []byte(sheet)}}

	want := []lyrics.LyricsText{{Lang: ChordProLang, Text: sheet}}
	if got := lyricsWithChords(fsys, 2, "Album/Song.mp3"); !reflect.DeepEqual(got, want) {
		t.Errorf("got %v, want %v", got, want)
	}
}

func TestSyncedLyricsComeBeforePlainOnes(t *testing.T) {
	fsys := fstest.MapFS{
		"1/Song.txt": {Data: []byte("Under a paper moon")},
		"1/Song.lrc": {Data: []byte(lrc)},
		"1/Song.cho": {Data: []byte(sheet)},
	}

	got := lyricsWithChords(fsys, 1, "Song.flac")
	if len(got) != 2 || got[0].Text != lrc {
		t.Errorf("got %v, want the .lrc first", got)
	}
}

func TestOnlyTheFileNameLosesItsExtension(t *testing.T) {
	fsys := fstest.MapFS{"1/Album 1.5/Song.cho": {Data: []byte(sheet)}}

	if got := lyricsWithChords(fsys, 1, "Album 1.5/Song.flac"); len(got) != 1 {
		t.Errorf("got %v, want the sheet", got)
	}
}

func TestWithoutAccessToTheLibraryNothingIsRead(t *testing.T) {
	fsys := fstest.MapFS{"0/Song.cho": {Data: []byte(sheet)}, "Song.cho": {Data: []byte(sheet)}}

	if got := lyricsWithChords(fsys, 0, ""); got != nil {
		t.Errorf("got %v, want nothing", got)
	}
}
