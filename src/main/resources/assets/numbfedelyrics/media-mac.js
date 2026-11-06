// Legge la canzone da Spotify e Apple Music su macOS. Solo lettura: non controlla i player
// e non apre le app. Il primo avvio chiede il permesso di Automazione di macOS.
function readPlayer(name, durationInMilliseconds) {
    try {
        var app = Application(name);
        if (!app.running()) {
            return null;
        }
        var state = String(app.playerState());
        if (state !== 'playing' && state !== 'paused') {
            return null;
        }
        var track = app.currentTrack();
        var duration = Number(track.duration()) || 0;
        var artwork = '';
        if (name === 'Spotify') {
            try {
                artwork = String(track.artworkUrl() || '');
            } catch (ignored) {
                artwork = '';
            }
        }
        return {
            active: true,
            app: name,
            title: String(track.name() || ''),
            artist: String(track.artist() || ''),
            album: String(track.album() || ''),
            playing: state === 'playing',
            positionMs: Math.round((Number(app.playerPosition()) || 0) * 1000),
            durationMs: Math.round(durationInMilliseconds ? duration : duration * 1000),
            artworkUrl: artwork
        };
    } catch (error) {
        return null;
    }
}

function run() {
    var players = [readPlayer('Spotify', true), readPlayer('Music', false)];
    var current = null;
    for (var i = 0; i < players.length; i++) {
        if (players[i] && (current === null || (players[i].playing && !current.playing))) {
            current = players[i];
        }
    }
    return JSON.stringify(current || { active: false });
}
