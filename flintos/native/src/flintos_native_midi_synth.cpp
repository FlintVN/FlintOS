
#include <math.h>
#include <string.h>
#include "flint.h"
#include "flint_native_common.h"
#include "flintos_native_midi_synth.h"
#include "flintos_midi_wave_tables.h"

#define MIDI_VOICES             24
#define MIDI_CHANNELS           16
#define MIDI_DRUM_CHANNEL       9

#define CTRL_BLOCK              32

#define WAVE_LEVEL0_FREQ        32.703f     /* Highest fundamental of the first band-limited table (C1) */

#define T60                     6.9078f     /* ln(1000), time constants are given as time to -60 dB */
#define ENV_SILENCE             0.001f
#define MASTER_GAIN             1.6f
#define LIMIT_LEVEL             30000.0f
#define LIMIT_RELEASE_MS        200
#define SOFT_KNEE               28000
#define VIBRATO_RATE            5.5f
#define VIBRATO_DELAY_MS        250

#define REV_COMBS               4
#define REV_ALLPASSES           2
#define REV_COMB_MAX            1480
#define REV_ALLPASS_MAX         610
#define REV_FEEDBACK            27525       /* 0.84 in Q15 */
#define REV_DAMP                8192        /* 0.25 in Q15 */
#define REV_INPUT_SHIFT         3
#define REV_WET                 11469       /* 0.35 in Q15 */
#define REV_DEFAULT_SEND        40

enum {
    WAVE_SINE,
    WAVE_TRIANGLE,
    WAVE_SQUARE,
    WAVE_SAW,
    WAVE_PULSE,
    WAVE_ORGAN,
    WAVE_EPIANO,
    WAVE_CHOIR,
    WAVE_COUNT,
};

enum {
    STAGE_OFF,
    STAGE_ATTACK,
    STAGE_DECAY,
    STAGE_SUSTAIN,
    STAGE_RELEASE,
    STAGE_FADE,         /* Ramping to zero during the last block before the voice is freed */
};

enum {
    NOISE_NONE,
    NOISE_LOWPASS,
    NOISE_HIGHPASS,
    NOISE_METALLIC,
    NOISE_CYMBAL,
};

struct MidiPatch {
    uint8_t wave;
    uint8_t sustain;        /* Percent of full level */
    uint8_t vibrato;        /* Cents */
    uint8_t gain;           /* Percent */
    uint16_t attack;        /* ms, linear */
    uint16_t decay;         /* ms to -60 dB towards the sustain level */
    uint16_t release;       /* ms to -60 dB */
    uint8_t cutStart;       /* Low-pass cutoff in quarters of the note frequency, 0 = no filter */
    uint8_t cutEnd;
    uint16_t cutTime;       /* ms for the cutoff to move from cutStart to cutEnd */
};

enum {
    P_PIANO, P_EPIANO, P_HARPSI, P_CHROM, P_MARIMBA, P_ORGAN, P_ACCORD, P_NYLON, P_STEEL,
    P_DIST, P_BASS, P_SYNBASS, P_STRINGS, P_PIZZ, P_HARP, P_TIMPANI, P_ENSEMBLE, P_CHOIR,
    P_BRASS, P_REED, P_PIPE, P_LEAD, P_PAD, P_FX, P_ETHNIC, P_PERC, P_HORN, P_COUNT,
};

static const MidiPatch PATCHES[P_COUNT] = {
    /* wave          sus vib gain  att  decay   rel  cS  cE    cT */
    { WAVE_SAW,        0,  0, 100,   1, 7000,  500, 40,  8, 1500 },     /* Piano */
    { WAVE_EPIANO,     0,  0, 110,   1, 4500,  400,  0,  0,    0 },     /* Electric piano */
    { WAVE_PULSE,      0,  0,  80,   1, 2500,  200, 64, 16,  800 },     /* Harpsichord, clavinet */
    { WAVE_SINE,       0,  0, 100,   1, 3000,  800,  0,  0,    0 },     /* Celesta, glockenspiel, bells */
    { WAVE_SINE,       0,  0, 110,   1,  700,  200,  0,  0,    0 },     /* Marimba, xylophone */
    { WAVE_ORGAN,    100,  0,  75,   6,    0,  120,  0,  0,    0 },     /* Organ */
    { WAVE_SQUARE,    90,  8,  75,  25,  300,  150, 16, 16,    0 },     /* Accordion, harmonica */
    { WAVE_TRIANGLE,   0,  0, 110,   1, 3000,  300, 24,  6,  600 },     /* Nylon guitar */
    { WAVE_SAW,        0,  0,  90,   1, 3500,  300, 48,  8,  700 },     /* Steel, jazz, clean guitar */
    { WAVE_SQUARE,    70,  0,  65,   2, 2000,  150, 24, 24,    0 },     /* Overdrive, distortion guitar */
    { WAVE_SAW,       30,  0, 127,   2, 1500,  120, 16,  4,  300 },     /* Bass */
    { WAVE_SAW,       70,  0, 127,   2,  600,  100, 48,  8,  250 },     /* Synth bass */
    { WAVE_SAW,       90, 15,  80,  90,  400,  400, 16, 16,    0 },     /* Solo strings */
    { WAVE_SAW,        0,  0, 100,   1,  600,  150, 24,  4,  200 },     /* Pizzicato */
    { WAVE_TRIANGLE,   0,  0, 110,   1, 3500, 1200, 24,  8, 1000 },     /* Harp */
    { WAVE_TRIANGLE,   0,  0, 130,   3, 2000,  800, 12,  4,  500 },     /* Timpani */
    { WAVE_SAW,       90, 10,  60, 200,  400,  700, 12, 12,    0 },     /* String ensemble */
    { WAVE_CHOIR,     90, 18,  20, 180,  300,  600,  0,  0,    0 },     /* Choir, voice */
    { WAVE_SAW,       85,  8,  80,  35,  400,  150,  6, 24,  150 },     /* Brass */
    { WAVE_PULSE,     85, 12,  80,  30,  300,  150, 20, 20,    0 },     /* Reed */
    { WAVE_TRIANGLE,  90, 15, 100,  45,  300,  180,  8,  8,    0 },     /* Pipe */
    { WAVE_SQUARE,    85, 10,  70,   5,  400,  150, 40, 24,  300 },     /* Synth lead */
    { WAVE_SAW,       90,  6,  75, 400,  800, 1500,  8, 14, 1500 },     /* Synth pad */
    { WAVE_SAW,       60,  0,  70, 100, 1500, 1200, 32,  8, 1500 },     /* Synth effects, sound effects */
    { WAVE_PULSE,      0,  0,  90,   1, 2500,  300, 48,  8,  500 },     /* Sitar, banjo, koto */
    { WAVE_SINE,       0,  0, 120,   1,  500,  150,  0,  0,    0 },     /* Pitched percussion */
    { WAVE_SAW,       85,  6,  66,  45,  400,  200,  4, 10,  200 },     /* French horn, tuba */
};

static const uint8_t PROGRAM_MAP[128] = {
    P_PIANO, P_PIANO, P_PIANO, P_PIANO, P_EPIANO, P_EPIANO, P_HARPSI, P_HARPSI,
    P_CHROM, P_CHROM, P_CHROM, P_CHROM, P_MARIMBA, P_MARIMBA, P_CHROM, P_CHROM,
    P_ORGAN, P_ORGAN, P_ORGAN, P_ORGAN, P_ORGAN, P_ACCORD, P_ACCORD, P_ACCORD,
    P_NYLON, P_STEEL, P_STEEL, P_STEEL, P_STEEL, P_DIST, P_DIST, P_STEEL,
    P_BASS, P_BASS, P_BASS, P_BASS, P_BASS, P_BASS, P_SYNBASS, P_SYNBASS,
    P_STRINGS, P_STRINGS, P_STRINGS, P_STRINGS, P_STRINGS, P_PIZZ, P_HARP, P_TIMPANI,
    P_ENSEMBLE, P_ENSEMBLE, P_ENSEMBLE, P_ENSEMBLE, P_CHOIR, P_CHOIR, P_CHOIR, P_BRASS,
    P_BRASS, P_BRASS, P_HORN, P_BRASS, P_HORN, P_BRASS, P_BRASS, P_BRASS,
    P_REED, P_REED, P_REED, P_REED, P_REED, P_REED, P_REED, P_REED,
    P_PIPE, P_PIPE, P_PIPE, P_PIPE, P_PIPE, P_PIPE, P_PIPE, P_PIPE,
    P_LEAD, P_LEAD, P_LEAD, P_LEAD, P_LEAD, P_LEAD, P_LEAD, P_LEAD,
    P_PAD, P_PAD, P_PAD, P_PAD, P_PAD, P_PAD, P_PAD, P_PAD,
    P_FX, P_FX, P_FX, P_FX, P_FX, P_FX, P_FX, P_FX,
    P_ETHNIC, P_ETHNIC, P_ETHNIC, P_ETHNIC, P_CHROM, P_REED, P_STRINGS, P_REED,
    P_CHROM, P_PERC, P_PERC, P_PERC, P_PERC, P_PERC, P_PERC, P_FX,
    P_FX, P_FX, P_FX, P_FX, P_FX, P_FX, P_FX, P_FX,
};

struct DrumDef {
    float toneStart;        /* Hz, 0 = no tone */
    float toneEnd;
    uint16_t sweep;         /* ms */
    uint16_t toneDecay;     /* ms to -60 dB */
    float toneLevel;
    uint16_t noiseDecay;    /* ms to -60 dB */
    float noiseLevel;
    uint8_t noiseType;
    float noiseCut;         /* Hz */
};

static const float METALLIC_FREQS[6] = { 205.3f, 304.4f, 369.6f, 522.7f, 540.0f, 800.0f };

struct MidiVoice {
    uint8_t stage;
    uint8_t channel;
    uint8_t note;
    uint8_t velocity;
    uint8_t drum;
    uint8_t sustained;
    uint8_t filterOn;
    uint8_t noiseType;
    uint8_t revSend;
    const MidiPatch *patch;
    const int16_t *table;
    uint32_t phase;
    uint32_t inc;           /* Current increment, including vibrato or drum sweep */
    uint32_t incBend;       /* Increment of the note including pitch bend and transposition */
    uint32_t minInc;
    float freq;             /* Frequency of the note without pitch bend */
    float level;
    float level2;
    float sustainLevel;
    float attackStep;
    float decayCoef;
    float decay2Coef;
    float releaseCoef;
    float sweepCoef;
    float gain;
    float gain1;
    float gain2;
    float cut;
    float cutEnd;
    float cutCoef;
    float velBright;
    float lfo;
    uint32_t blocks;
    int32_t amp;
    int32_t ampStep;
    int32_t amp2;
    int32_t amp2Step;
    int32_t fa;
    int32_t y1;
    int32_t y2;
    uint32_t mph[6];
    uint32_t age;
};

struct MidiChannel {
    uint8_t program;
    uint8_t volume;
    uint8_t expression;
    uint8_t sustain;
    uint8_t modulation;
    uint8_t reverb;
    uint8_t bendRange;
    uint8_t rpnMsb;
    uint8_t rpnLsb;
    int16_t bend;
    float bendFactor;
};

struct MidiReverb {
    int16_t comb[REV_COMBS][REV_COMB_MAX];
    int16_t allpass[REV_ALLPASSES][REV_ALLPASS_MAX];
    uint16_t combLen[REV_COMBS];
    uint16_t combPos[REV_COMBS];
    uint16_t allpassLen[REV_ALLPASSES];
    uint16_t allpassPos[REV_ALLPASSES];
    int32_t combFilt[REV_COMBS];
    int32_t peak;
};

struct MidiSynth {
    uint32_t sampleRate;
    uint32_t noise;
    uint32_t ageCounter;
    uint32_t blockPos;
    float pitchFactor;      /* Global transposition, kept across resets */
    float limGain;
    float limRelease;
    float lfoStep;
    float tableScale;       /* Maps frequencies to the sample rate the wave tables were built for */
    uint32_t vibDelayBlocks;
    uint32_t metInc[6];
    MidiChannel channels[MIDI_CHANNELS];
    MidiVoice voices[MIDI_VOICES];
    int32_t mix[CTRL_BLOCK];
    int32_t rev[CTRL_BLOCK];
    MidiReverb reverb;
};

class JMidiSynth : public JObject {
public:
    uintptr_t getHandle(void) { return (uintptr_t)getFieldByIndex(0)->getInt64(); }
    void setHandle(uintptr_t val) { getFieldByIndex(0)->setInt64((int64_t)val); }
private:
    JMidiSynth(const JMidiSynth &) = delete;
    void operator=(const JMidiSynth &) = delete;
};

static_assert(MIDI_WAVE_COUNT == WAVE_COUNT, "Wave tables do not match the waveform list");

static float levelTopFreq(uint32_t level) {
    return WAVE_LEVEL0_FREQ * (float)(1 << level);
}

static const int16_t *selectTable(MidiSynth *s, uint32_t wave, float freq) {
    freq *= s->tableScale;
    for (uint32_t k = 0; k < MIDI_WAVE_LEVELS - 1; k++) {
        if (freq <= levelTopFreq(k))
            return MIDI_WAVE_TABLES[wave][k];
    }
    return MIDI_WAVE_TABLES[wave][MIDI_WAVE_LEVELS - 1];
}

static float blockCoef(MidiSynth *s, uint32_t ms) {
    if (ms == 0) return 0.0f;
    return expf(-T60 * (float)CTRL_BLOCK * 1000.0f / ((float)ms * (float)s->sampleRate));
}

static uint32_t freqToInc(MidiSynth *s, float freq) {
    float maxFreq = (float)s->sampleRate * 0.49f;
    if (freq > maxFreq) freq = maxFreq;
    if (freq < 0) freq = 0;
    return (uint32_t)(freq * (4294967296.0f / (float)s->sampleRate));
}

static float noteToFreq(uint32_t note) {
    return 440.0f * powf(2.0f, ((float)note - 69.0f) / 12.0f);
}

static int32_t lowpassCoef(MidiSynth *s, float fc) {
    float maxFreq = (float)s->sampleRate * 0.45f;
    if (fc >= maxFreq) return 16384;
    if (fc < 10.0f) fc = 10.0f;
    return (int32_t)((1.0f - expf(-2.0f * (float)M_PI * fc / (float)s->sampleRate)) * 16384.0f);
}

static inline int32_t nextNoise(uint32_t *state) {
    uint32_t x = *state;
    x ^= x << 13;
    x ^= x >> 17;
    x ^= x << 5;
    *state = x;
    return (int32_t)(int16_t)(x >> 16);
}

static inline int16_t sat16(int32_t x) {
    if (x > 32767) return 32767;
    if (x < -32768) return -32768;
    return (int16_t)x;
}

static void resetReverb(MidiSynth *s) {
    static const uint16_t combLens[REV_COMBS] = { 1116, 1188, 1277, 1356 };
    static const uint16_t allpassLens[REV_ALLPASSES] = { 556, 441 };
    MidiReverb *r = &s->reverb;
    memset(r, 0, sizeof(MidiReverb));
    for (uint32_t i = 0; i < REV_COMBS; i++) {
        uint32_t len = combLens[i] * s->sampleRate / 44100;
        r->combLen[i] = (uint16_t)((len < 1) ? 1 : ((len > REV_COMB_MAX) ? REV_COMB_MAX : len));
    }
    for (uint32_t i = 0; i < REV_ALLPASSES; i++) {
        uint32_t len = allpassLens[i] * s->sampleRate / 44100;
        r->allpassLen[i] = (uint16_t)((len < 1) ? 1 : ((len > REV_ALLPASS_MAX) ? REV_ALLPASS_MAX : len));
    }
}

static void resetChannel(MidiChannel *c) {
    c->program = 0;
    c->volume = 100;
    c->expression = 127;
    c->sustain = 0;
    c->modulation = 0;
    c->reverb = REV_DEFAULT_SEND;
    c->bendRange = 2;
    c->rpnMsb = 127;
    c->rpnLsb = 127;
    c->bend = 0;
    c->bendFactor = 1.0f;
}

static void resetSynth(MidiSynth *s) {
    for (uint32_t i = 0; i < MIDI_CHANNELS; i++)
        resetChannel(&s->channels[i]);
    memset(s->voices, 0, sizeof(s->voices));
    s->ageCounter = 0;
    s->blockPos = 0;
    s->limGain = 1.0f;
    resetReverb(s);
}

static void updateGain(MidiSynth *s, MidiVoice *v) {
    MidiChannel *c = &s->channels[v->channel];
    float vel = (float)v->velocity / 127.0f;
    float vol = (float)c->volume / 127.0f;
    float expr = (float)c->expression / 127.0f;
    v->gain = vel * vel * vol * vol * expr * expr * MASTER_GAIN;
    if (!v->drum)
        v->gain *= (float)v->patch->gain / 100.0f;
    v->revSend = c->reverb;
}

static void releaseVoice(MidiVoice *v) {
    if (v->stage == STAGE_OFF || v->stage == STAGE_RELEASE || v->stage == STAGE_FADE) return;
    v->stage = STAGE_RELEASE;
    v->sustained = 0;
}

static MidiVoice *allocVoice(MidiSynth *s, uint32_t ch, uint32_t note, bool *reused) {
    MidiVoice *idle = NULL;
    MidiVoice *released = NULL;
    MidiVoice *oldest = NULL;
    *reused = false;
    for (uint32_t i = 0; i < MIDI_VOICES; i++) {
        MidiVoice *v = &s->voices[i];
        if (v->stage == STAGE_OFF) {
            if (idle == NULL) idle = v;
            continue;
        }
        if (v->channel == ch && v->note == note) {
            *reused = true;
            return v;
        }
        if (v->stage == STAGE_RELEASE || v->stage == STAGE_FADE) {
            if (released == NULL || v->level < released->level) released = v;
        }
        else if (oldest == NULL || v->age < oldest->age)
            oldest = v;
    }
    MidiVoice *v = (idle != NULL) ? idle : ((released != NULL) ? released : oldest);
    v->phase = 0;
    v->amp = 0;
    v->ampStep = 0;
    v->amp2 = 0;
    v->amp2Step = 0;
    v->y1 = 0;
    v->y2 = 0;
    v->level = 0;
    v->level2 = 0;
    return v;
}

static void getDrumDef(uint32_t note, DrumDef *d) {
    memset(d, 0, sizeof(DrumDef));
    d->noiseType = NOISE_NONE;
    switch (note) {
        case 35: case 36:   /* Kick */
            d->toneStart = 150; d->toneEnd = 48; d->sweep = 60; d->toneDecay = 450; d->toneLevel = 1.0f;
            d->noiseDecay = 20; d->noiseLevel = 0.25f; d->noiseType = NOISE_HIGHPASS; d->noiseCut = 1500;
            break;
        case 37:            /* Side stick */
            d->toneStart = d->toneEnd = 1700; d->toneDecay = 60; d->toneLevel = 0.4f;
            d->noiseDecay = 40; d->noiseLevel = 0.4f; d->noiseType = NOISE_HIGHPASS; d->noiseCut = 3000;
            break;
        case 38: case 40:   /* Snare */
            d->toneStart = 200; d->toneEnd = 165; d->sweep = 50; d->toneDecay = 160; d->toneLevel = 0.55f;
            d->noiseDecay = 280; d->noiseLevel = 0.65f; d->noiseType = NOISE_HIGHPASS; d->noiseCut = 1200;
            break;
        case 39:            /* Hand clap */
            d->noiseDecay = 260; d->noiseLevel = 0.75f; d->noiseType = NOISE_HIGHPASS; d->noiseCut = 900;
            break;
        case 41: case 43: case 45: case 47: case 48: case 50: {    /* Toms */
            float f = 80.0f * powf(2.0f, (float)(note - 41) / 8.0f);
            d->toneStart = f; d->toneEnd = f * 0.75f; d->sweep = 150; d->toneDecay = 600; d->toneLevel = 0.9f;
            d->noiseDecay = 50; d->noiseLevel = 0.12f; d->noiseType = NOISE_LOWPASS; d->noiseCut = 3000;
            break;
        }
        case 42:            /* Closed hi-hat */
            d->noiseDecay = 80; d->noiseLevel = 0.4f; d->noiseType = NOISE_METALLIC; d->noiseCut = 7000;
            break;
        case 44:            /* Pedal hi-hat */
            d->noiseDecay = 50; d->noiseLevel = 0.35f; d->noiseType = NOISE_METALLIC; d->noiseCut = 7000;
            break;
        case 46:            /* Open hi-hat */
            d->noiseDecay = 600; d->noiseLevel = 0.4f; d->noiseType = NOISE_METALLIC; d->noiseCut = 7000;
            break;
        case 49: case 57:   /* Crash */
            d->noiseDecay = 2200; d->noiseLevel = 0.4f; d->noiseType = NOISE_CYMBAL; d->noiseCut = 5000;
            break;
        case 52:            /* Chinese cymbal */
            d->noiseDecay = 1500; d->noiseLevel = 0.4f; d->noiseType = NOISE_CYMBAL; d->noiseCut = 3000;
            break;
        case 55:            /* Splash */
            d->noiseDecay = 1000; d->noiseLevel = 0.4f; d->noiseType = NOISE_CYMBAL; d->noiseCut = 6000;
            break;
        case 51: case 59:   /* Ride */
            d->noiseDecay = 1600; d->noiseLevel = 0.3f; d->noiseType = NOISE_METALLIC; d->noiseCut = 6000;
            break;
        case 53:            /* Ride bell */
            d->toneStart = d->toneEnd = 900; d->toneDecay = 900; d->toneLevel = 0.25f;
            d->noiseDecay = 1000; d->noiseLevel = 0.25f; d->noiseType = NOISE_METALLIC; d->noiseCut = 5000;
            break;
        case 54:            /* Tambourine */
            d->noiseDecay = 300; d->noiseLevel = 0.35f; d->noiseType = NOISE_CYMBAL; d->noiseCut = 8000;
            break;
        case 56:            /* Cowbell */
            d->toneStart = d->toneEnd = 800; d->toneDecay = 350; d->toneLevel = 0.4f;
            d->noiseDecay = 350; d->noiseLevel = 0.25f; d->noiseType = NOISE_METALLIC; d->noiseCut = 2000;
            break;
        case 58:            /* Vibraslap */
            d->noiseDecay = 600; d->noiseLevel = 0.3f; d->noiseType = NOISE_HIGHPASS; d->noiseCut = 2500;
            break;
        case 60: case 61: case 62: case 63: case 64: case 65: case 66: case 67: case 68: {
            static const uint16_t freqs[9] = { 400, 300, 330, 300, 200, 440, 330, 900, 700 };
            static const uint16_t decays[9] = { 220, 250, 120, 350, 400, 450, 450, 600, 600 };
            float f = freqs[note - 60];
            d->toneStart = f; d->toneEnd = f * 0.92f; d->sweep = 40; d->toneDecay = decays[note - 60];
            d->toneLevel = (note >= 67) ? 0.4f : 0.7f;
            if (note == 65 || note == 66) {
                d->noiseDecay = 150; d->noiseLevel = 0.15f; d->noiseType = NOISE_HIGHPASS; d->noiseCut = 3000;
            }
            break;
        }
        case 69: case 70:   /* Cabasa, maracas */
            d->noiseDecay = (note == 69) ? 90 : 70; d->noiseLevel = 0.35f; d->noiseType = NOISE_HIGHPASS;
            d->noiseCut = (note == 69) ? 6000 : 7000;
            break;
        case 71: case 72:   /* Whistle */
            d->toneStart = d->toneEnd = (note == 71) ? 2000 : 1800; d->toneDecay = (note == 71) ? 250 : 900;
            d->toneLevel = 0.3f;
            break;
        case 73: case 74:   /* Guiro */
            d->noiseDecay = (note == 73) ? 150 : 450; d->noiseLevel = 0.35f; d->noiseType = NOISE_HIGHPASS;
            d->noiseCut = 3000;
            break;
        case 75: case 76: case 77: {   /* Claves, wood blocks */
            static const uint16_t freqs[3] = { 2500, 1000, 800 };
            d->toneStart = d->toneEnd = freqs[note - 75]; d->toneDecay = 90; d->toneLevel = 0.55f;
            break;
        }
        case 78: case 79:   /* Cuica */
            d->toneStart = (note == 78) ? 600 : 350; d->toneEnd = d->toneStart * 0.72f; d->sweep = 100;
            d->toneDecay = (note == 78) ? 200 : 400; d->toneLevel = 0.4f;
            break;
        case 80: case 81:   /* Triangle */
            d->toneStart = d->toneEnd = 3200; d->toneDecay = (note == 80) ? 150 : 1500; d->toneLevel = 0.25f;
            d->noiseDecay = d->toneDecay; d->noiseLevel = 0.12f; d->noiseType = NOISE_METALLIC; d->noiseCut = 6000;
            break;
        default:
            d->noiseDecay = 100; d->noiseLevel = 0.3f; d->noiseType = NOISE_HIGHPASS; d->noiseCut = 2000;
            break;
    }
}

static void setupDrum(MidiSynth *s, MidiVoice *v, uint32_t note) {
    DrumDef d;
    getDrumDef(note, &d);
    v->drum = 1;
    v->patch = NULL;
    v->stage = STAGE_DECAY;
    v->table = selectTable(s, WAVE_SINE, d.toneStart);
    v->inc = freqToInc(s, d.toneStart);
    v->incBend = v->inc;
    v->minInc = freqToInc(s, d.toneEnd);
    v->sweepCoef = blockCoef(s, d.sweep);
    v->level = (d.noiseType != NOISE_NONE) ? 1.0f : 0.0f;
    v->level2 = (d.toneStart > 0) ? 1.0f : 0.0f;
    v->decayCoef = blockCoef(s, d.noiseDecay);
    v->decay2Coef = blockCoef(s, d.toneDecay);
    v->releaseCoef = blockCoef(s, 150);
    v->gain1 = d.noiseLevel;
    v->gain2 = d.toneLevel;
    v->noiseType = d.noiseType;
    v->fa = lowpassCoef(s, d.noiseCut);
    v->filterOn = 0;
    for (uint32_t i = 0; i < 6; i++)
        v->mph[i] = (uint32_t)i * 0x2AAAAAAAu;
}

static void setupMelodic(MidiSynth *s, MidiVoice *v, MidiChannel *c, uint32_t note, bool reused) {
    const MidiPatch *p = &PATCHES[PROGRAM_MAP[c->program & 0x7F]];
    v->drum = 0;
    v->patch = p;
    v->stage = STAGE_ATTACK;
    v->freq = noteToFreq(note);
    float f = v->freq * c->bendFactor * s->pitchFactor;
    v->table = selectTable(s, p->wave, f);
    v->incBend = freqToInc(s, f);
    v->inc = v->incBend;
    v->sustainLevel = (float)p->sustain / 100.0f;
    v->attackStep = (float)CTRL_BLOCK * 1000.0f / ((float)(p->attack ? p->attack : 1) * (float)s->sampleRate);
    v->decayCoef = blockCoef(s, p->decay);
    v->releaseCoef = blockCoef(s, p->release);
    v->filterOn = (p->cutStart != 0);
    v->cut = (float)p->cutStart / 4.0f;
    v->cutEnd = (float)p->cutEnd / 4.0f;
    v->cutCoef = blockCoef(s, p->cutTime);
    v->velBright = 0.5f + (float)v->velocity / 127.0f;
    v->lfo = 0;
    v->blocks = 0;
    if (!reused) {
        v->y1 = 0;
        v->y2 = 0;
    }
}

static void noteOff(MidiSynth *s, uint32_t ch, uint32_t note) {
    if (ch == MIDI_DRUM_CHANNEL) return;
    MidiChannel *c = &s->channels[ch];
    for (uint32_t i = 0; i < MIDI_VOICES; i++) {
        MidiVoice *v = &s->voices[i];
        if (v->stage == STAGE_OFF || v->stage == STAGE_RELEASE || v->stage == STAGE_FADE)
            continue;
        if (v->channel != ch || v->note != note)
            continue;
        if (c->sustain)
            v->sustained = 1;
        else
            releaseVoice(v);
    }
}

static void noteOn(MidiSynth *s, uint32_t ch, uint32_t note, uint32_t vel) {
    if (vel == 0) return noteOff(s, ch, note);
    MidiChannel *c = &s->channels[ch];
    bool reused;
    MidiVoice *v = allocVoice(s, ch, note, &reused);
    v->channel = (uint8_t)ch;
    v->note = (uint8_t)note;
    v->velocity = (uint8_t)vel;
    v->sustained = 0;
    v->age = ++s->ageCounter;
    if (ch == MIDI_DRUM_CHANNEL)
        setupDrum(s, v, note);
    else
        setupMelodic(s, v, c, note, reused);
    updateGain(s, v);
}

static void updateVoicePitch(MidiSynth *s, uint32_t ch) {
    if (ch == MIDI_DRUM_CHANNEL) return;
    float factor = s->channels[ch].bendFactor * s->pitchFactor;
    for (uint32_t i = 0; i < MIDI_VOICES; i++) {
        MidiVoice *v = &s->voices[i];
        if (v->stage != STAGE_OFF && v->channel == ch && !v->drum) {
            float f = v->freq * factor;
            v->table = selectTable(s, v->patch->wave, f);
            v->incBend = freqToInc(s, f);
            v->inc = v->incBend;
        }
    }
}

static void updateBend(MidiSynth *s, uint32_t ch) {
    MidiChannel *c = &s->channels[ch];
    c->bendFactor = powf(2.0f, ((float)c->bend * (float)c->bendRange) / (8192.0f * 12.0f));
    updateVoicePitch(s, ch);
}

static void setPitch(MidiSynth *s, int32_t milliSemitones) {
    s->pitchFactor = powf(2.0f, (float)milliSemitones / 12000.0f);
    for (uint32_t ch = 0; ch < MIDI_CHANNELS; ch++)
        updateVoicePitch(s, ch);
}

static void updateChannelGain(MidiSynth *s, uint32_t ch) {
    for (uint32_t i = 0; i < MIDI_VOICES; i++) {
        MidiVoice *v = &s->voices[i];
        if (v->stage != STAGE_OFF && v->channel == ch)
            updateGain(s, v);
    }
}

static void releaseChannel(MidiSynth *s, uint32_t ch, bool sustainedOnly) {
    for (uint32_t i = 0; i < MIDI_VOICES; i++) {
        MidiVoice *v = &s->voices[i];
        if (v->stage != STAGE_OFF && v->channel == ch && (!sustainedOnly || v->sustained))
            releaseVoice(v);
    }
}

static void controlChange(MidiSynth *s, uint32_t ch, uint32_t ctrl, uint32_t val) {
    MidiChannel *c = &s->channels[ch];
    switch (ctrl) {
        case 1:     /* Modulation wheel */
            c->modulation = (uint8_t)val;
            break;
        case 6:     /* Data entry MSB */
            if (c->rpnMsb == 0 && c->rpnLsb == 0) {
                c->bendRange = (uint8_t)((val > 24) ? 24 : val);
                updateBend(s, ch);
            }
            break;
        case 7:     /* Channel volume */
            c->volume = (uint8_t)val;
            updateChannelGain(s, ch);
            break;
        case 11:    /* Expression */
            c->expression = (uint8_t)val;
            updateChannelGain(s, ch);
            break;
        case 64:    /* Sustain pedal */
            c->sustain = (val >= 64);
            if (!c->sustain)
                releaseChannel(s, ch, true);
            break;
        case 91:    /* Reverb send */
            c->reverb = (uint8_t)val;
            updateChannelGain(s, ch);
            break;
        case 100:   /* RPN LSB */
            c->rpnLsb = (uint8_t)val;
            break;
        case 101:   /* RPN MSB */
            c->rpnMsb = (uint8_t)val;
            break;
        case 120:   /* All sound off */
            for (uint32_t i = 0; i < MIDI_VOICES; i++) {
                MidiVoice *v = &s->voices[i];
                if (v->stage != STAGE_OFF && v->channel == ch)
                    v->stage = STAGE_FADE;
            }
            break;
        case 121:   /* Reset all controllers */
            c->expression = 127;
            c->sustain = 0;
            c->modulation = 0;
            c->bend = 0;
            c->rpnMsb = 127;
            c->rpnLsb = 127;
            updateBend(s, ch);
            updateChannelGain(s, ch);
            releaseChannel(s, ch, true);
            break;
        case 123: case 124: case 125: case 126: case 127:   /* All notes off */
            releaseChannel(s, ch, false);
            break;
        default:
            break;
    }
}

static void sendMessage(MidiSynth *s, uint32_t msg) {
    uint32_t status = msg & 0xFF;
    uint32_t d1 = (msg >> 8) & 0x7F;
    uint32_t d2 = (msg >> 16) & 0x7F;
    uint32_t ch = status & 0x0F;
    switch (status & 0xF0) {
        case 0x80:
            noteOff(s, ch, d1);
            break;
        case 0x90:
            noteOn(s, ch, d1, d2);
            break;
        case 0xB0:
            controlChange(s, ch, d1, d2);
            break;
        case 0xC0:
            s->channels[ch].program = (uint8_t)d1;
            break;
        case 0xE0:
            s->channels[ch].bend = (int16_t)((int32_t)(d1 | (d2 << 7)) - 8192);
            updateBend(s, ch);
            break;
        case 0xF0:
            if (status == 0xFF)     /* System reset */
                resetSynth(s);
            break;
        default:                    /* Aftertouch and channel pressure are ignored */
            break;
    }
}

static void controlMelodic(MidiSynth *s, MidiVoice *v) {
    const MidiPatch *p = v->patch;
    switch (v->stage) {
        case STAGE_ATTACK:
            v->level += v->attackStep;
            if (v->level >= 1.0f) {
                v->level = 1.0f;
                v->stage = STAGE_DECAY;
            }
            break;
        case STAGE_DECAY:
            v->level = v->sustainLevel + (v->level - v->sustainLevel) * v->decayCoef;
            if (v->level - v->sustainLevel < ENV_SILENCE) {
                v->level = v->sustainLevel;
                v->stage = (v->level > 0) ? STAGE_SUSTAIN : STAGE_FADE;
            }
            break;
        case STAGE_RELEASE:
            v->level *= v->releaseCoef;
            if (v->level < ENV_SILENCE)
                v->stage = STAGE_FADE;
            break;
        default:
            break;
    }

    int32_t target = (v->stage == STAGE_FADE) ? 0 : (int32_t)(v->level * v->gain * 16384.0f);
    v->ampStep = (target - v->amp) / CTRL_BLOCK;

    if (v->filterOn) {
        v->cut = v->cutEnd + (v->cut - v->cutEnd) * v->cutCoef;
        float f = (float)v->incBend * ((float)s->sampleRate / 4294967296.0f);
        v->fa = lowpassCoef(s, f * v->cut * v->velBright);
    }

    float cents = (float)s->channels[v->channel].modulation * (50.0f / 127.0f);
    if (p->vibrato && v->blocks > s->vibDelayBlocks) {
        float ramp = (float)(v->blocks - s->vibDelayBlocks) / (float)s->vibDelayBlocks;
        cents += (float)p->vibrato * ((ramp > 1.0f) ? 1.0f : ramp);
    }
    if (cents > 0) {
        v->lfo += s->lfoStep;
        if (v->lfo > 2.0f * (float)M_PI) v->lfo -= 2.0f * (float)M_PI;
        v->inc = (uint32_t)((float)v->incBend * (1.0f + cents * 0.000577623f * sinf(v->lfo)));
    }
    else
        v->inc = v->incBend;
    v->blocks++;
}

static void controlDrum(MidiSynth *s, MidiVoice *v) {
    if (v->stage == STAGE_RELEASE) {
        v->level *= v->releaseCoef;
        v->level2 *= v->releaseCoef;
    }
    v->level *= v->decayCoef;
    v->level2 *= v->decay2Coef;
    if (v->inc > v->minInc)
        v->inc = v->minInc + (uint32_t)((float)(v->inc - v->minInc) * v->sweepCoef);
    if (v->stage != STAGE_FADE && v->level * v->gain1 < ENV_SILENCE && v->level2 * v->gain2 < ENV_SILENCE)
        v->stage = STAGE_FADE;

    bool fade = (v->stage == STAGE_FADE);
    int32_t target = fade ? 0 : (int32_t)(v->level * v->gain * v->gain1 * 16384.0f);
    int32_t target2 = fade ? 0 : (int32_t)(v->level2 * v->gain * v->gain2 * 16384.0f);
    v->ampStep = (target - v->amp) / CTRL_BLOCK;
    v->amp2Step = (target2 - v->amp2) / CTRL_BLOCK;
}

static void controlVoice(MidiSynth *s, MidiVoice *v) {
    if (v->stage == STAGE_FADE && v->amp <= 0 && v->amp2 <= 0) {
        v->stage = STAGE_OFF;
        return;
    }
    if (v->stage == STAGE_FADE) {
        /* Finish the fade during this block */
        v->ampStep = -v->amp / CTRL_BLOCK;
        v->amp2Step = -v->amp2 / CTRL_BLOCK;
        if (v->ampStep == 0) v->amp = 0;
        if (v->amp2Step == 0) v->amp2 = 0;
        return;
    }
    if (v->drum)
        controlDrum(s, v);
    else
        controlMelodic(s, v);
}

static inline int32_t tableSample(const int16_t *tbl, uint32_t phase) {
    uint32_t idx = phase >> (32 - MIDI_WAVE_BITS);
    int32_t frac = (int32_t)((phase >> (24 - MIDI_WAVE_BITS)) & 0xFF);
    int32_t a = tbl[idx];
    return a + (((tbl[idx + 1] - a) * frac) >> 8);
}

static void renderMelodic(MidiVoice *v, int32_t *mix, int32_t *rev, uint32_t n) {
    const int16_t *tbl = v->table;
    uint32_t phase = v->phase;
    uint32_t inc = v->inc;
    int32_t amp = v->amp;
    int32_t step = v->ampStep;
    int32_t send = v->revSend;

    if (v->filterOn) {
        int32_t fa = v->fa;
        int32_t y1 = v->y1;
        int32_t y2 = v->y2;
        for (uint32_t i = 0; i < n; i++) {
            int32_t x = tableSample(tbl, phase);
            phase += inc;
            y1 += ((x - y1) * fa) >> 14;
            y2 += ((y1 - y2) * fa) >> 14;
            int32_t o = (y2 * amp) >> 14;
            amp += step;
            mix[i] += o;
            rev[i] += (o * send) >> 7;
        }
        v->y1 = y1;
        v->y2 = y2;
    }
    else {
        for (uint32_t i = 0; i < n; i++) {
            int32_t x = tableSample(tbl, phase);
            phase += inc;
            int32_t o = (x * amp) >> 14;
            amp += step;
            mix[i] += o;
            rev[i] += (o * send) >> 7;
        }
    }

    v->phase = phase;
    v->amp = amp;
}

static void renderDrum(MidiSynth *s, MidiVoice *v, int32_t *mix, int32_t *rev, uint32_t n) {
    const int16_t *tbl = v->table;
    uint32_t phase = v->phase;
    uint32_t inc = v->inc;
    int32_t amp = v->amp;
    int32_t step = v->ampStep;
    int32_t amp2 = v->amp2;
    int32_t step2 = v->amp2Step;
    int32_t fa = v->fa;
    int32_t y1 = v->y1;
    int32_t y2 = v->y2;
    int32_t send = v->revSend;
    uint8_t type = v->noiseType;
    uint32_t noise = s->noise;

    for (uint32_t i = 0; i < n; i++) {
        int32_t o = 0;
        if (amp2 > 0 || step2 > 0) {
            o = (tableSample(tbl, phase) * amp2) >> 14;
            phase += inc;
        }
        if (type != NOISE_NONE) {
            int32_t x;
            if (type == NOISE_METALLIC || type == NOISE_CYMBAL) {
                int32_t m = 0;
                for (uint32_t k = 0; k < 6; k++) {
                    v->mph[k] += s->metInc[k];
                    m += (v->mph[k] & 0x80000000u) ? 5000 : -5000;
                }
                x = (type == NOISE_CYMBAL) ? ((m + nextNoise(&noise)) >> 1) : m;
            }
            else
                x = nextNoise(&noise);
            if (type == NOISE_LOWPASS) {
                y1 += ((x - y1) * fa) >> 14;
                y2 += ((y1 - y2) * fa) >> 14;
                o += (y2 * amp) >> 14;
            }
            else {
                x >>= 1;
                y1 += ((x - y1) * fa) >> 14;
                int32_t h = x - y1;
                y2 += ((h - y2) * fa) >> 14;
                o += ((h - y2) * amp) >> 13;
            }
        }
        amp += step;
        amp2 += step2;
        mix[i] += o;
        rev[i] += (o * send) >> 7;
    }

    v->phase = phase;
    v->amp = amp;
    v->amp2 = amp2;
    v->y1 = y1;
    v->y2 = y2;
    s->noise = noise;
}

static void processReverb(MidiSynth *s, int32_t *rev, int32_t *mix, uint32_t n) {
    MidiReverb *r = &s->reverb;
    int32_t peak = 0;
    for (uint32_t i = 0; i < n; i++) {
        int32_t in = rev[i] >> REV_INPUT_SHIFT;
        int32_t acc = 0;
        for (uint32_t c = 0; c < REV_COMBS; c++) {
            uint32_t pos = r->combPos[c];
            int32_t y = r->comb[c][pos];
            r->combFilt[c] = (y * (32768 - REV_DAMP) + r->combFilt[c] * REV_DAMP) >> 15;
            r->comb[c][pos] = sat16(in + ((r->combFilt[c] * REV_FEEDBACK) >> 15));
            if (++pos >= r->combLen[c]) pos = 0;
            r->combPos[c] = (uint16_t)pos;
            acc += y;
        }
        for (uint32_t a = 0; a < REV_ALLPASSES; a++) {
            uint32_t pos = r->allpassPos[a];
            int32_t b = r->allpass[a][pos];
            int32_t o = b - acc;
            r->allpass[a][pos] = sat16(acc + (b >> 1));
            if (++pos >= r->allpassLen[a]) pos = 0;
            r->allpassPos[a] = (uint16_t)pos;
            acc = o;
        }
        int32_t wet = (acc * REV_WET) >> 15;
        mix[i] += wet;
        if (wet < 0) wet = -wet;
        if (wet > peak) peak = wet;
    }
    r->peak = peak;
}

static inline int32_t softClip(int32_t x) {
    int32_t a = (x < 0) ? -x : x;
    if (a <= SOFT_KNEE) return x;
    int64_t over = a - SOFT_KNEE;
    const int64_t room = 32767 - SOFT_KNEE;
    int32_t y = SOFT_KNEE + (int32_t)((over * room) / (over + room));
    return (x < 0) ? -y : y;
}

static void outputBlock(MidiSynth *s, const int32_t *mix, int8_t *out, uint32_t n) {
    int32_t peak = 0;
    for (uint32_t i = 0; i < n; i++) {
        int32_t a = (mix[i] < 0) ? -mix[i] : mix[i];
        if (a > peak) peak = a;
    }
    float g0 = s->limGain;
    float g1;
    if ((float)peak * g0 > LIMIT_LEVEL) {
        g1 = LIMIT_LEVEL / (float)peak;
        g0 = g1;
    }
    else {
        float k = (float)n * s->limRelease;
        g1 = g0 + (1.0f - g0) * ((k > 1.0f) ? 1.0f : k);
        if ((float)peak * g1 > LIMIT_LEVEL)
            g1 = LIMIT_LEVEL / (float)peak;
    }
    float gs = (g1 - g0) / (float)n;
    float g = g0;
    for (uint32_t i = 0; i < n; i++) {
        g += gs;
        int32_t x = softClip((int32_t)((float)mix[i] * g));
        if (x > 32767) x = 32767;
        else if (x < -32768) x = -32768;
        *out++ = (int8_t)(x & 0xFF);
        *out++ = (int8_t)((x >> 8) & 0xFF);
    }
    s->limGain = g1;
}

static uint32_t renderSynth(MidiSynth *s, int8_t *out, uint32_t samples) {
    while (samples > 0) {
        uint32_t n = CTRL_BLOCK - s->blockPos;
        if (n > samples) n = samples;
        int32_t *mix = s->mix;
        int32_t *rev = s->rev;
        memset(mix, 0, n * sizeof(int32_t));
        memset(rev, 0, n * sizeof(int32_t));
        for (uint32_t i = 0; i < MIDI_VOICES; i++) {
            MidiVoice *v = &s->voices[i];
            if (v->stage == STAGE_OFF) continue;
            if (v->drum)
                renderDrum(s, v, mix, rev, n);
            else
                renderMelodic(v, mix, rev, n);
        }
        processReverb(s, rev, mix, n);
        outputBlock(s, mix, out, n);
        out += n * 2;
        samples -= n;
        s->blockPos += n;
        if (s->blockPos >= CTRL_BLOCK) {
            s->blockPos = 0;
            for (uint32_t i = 0; i < MIDI_VOICES; i++) {
                if (s->voices[i].stage != STAGE_OFF)
                    controlVoice(s, &s->voices[i]);
            }
        }
    }
    uint32_t active = 0;
    for (uint32_t i = 0; i < MIDI_VOICES; i++) {
        if (s->voices[i].stage != STAGE_OFF)
            active++;
    }
    if (active == 0 && s->reverb.peak > 8)
        active = 1;
    return active;
}

static MidiSynth *getSynth(FNIEnv *env, jobject obj) {
    uintptr_t hook = ((JMidiSynth *)obj)->getHandle();
    if (hook == -1) {
        env->throwNew(env->findClass("java/lang/IllegalStateException"), "The synthesizer has been closed");
        return NULL;
    }
    return (MidiSynth *)((Hook *)hook)->getHandle();
}

jlong NativeMidiSynth_Init(FNIEnv *env, jint sampleRate) {
    if (sampleRate <= 0) {
        env->throwNew(env->findClass("java/lang/IllegalArgumentException"), "Invalid sample rate");
        return -1;
    }

    FExec *exec = (FExec *)env;
    Flint *flint = exec->getFlint();

    MidiSynth *s = (MidiSynth *)FlintAPI::System::malloc(sizeof(MidiSynth));
    if (s == NULL) {
        env->throwNew(env->findClass("java/lang/OutOfMemoryError"));
        return -1;
    }

    s->sampleRate = (uint32_t)sampleRate;
    s->noise = 0x12345678;
    s->pitchFactor = 1.0f;
    s->tableScale = (float)MIDI_WAVE_RATE / (float)sampleRate;
    s->limRelease = 1000.0f / ((float)LIMIT_RELEASE_MS * (float)sampleRate);
    s->lfoStep = 2.0f * (float)M_PI * VIBRATO_RATE * (float)CTRL_BLOCK / (float)sampleRate;
    s->vibDelayBlocks = (VIBRATO_DELAY_MS * (uint32_t)sampleRate) / (1000 * CTRL_BLOCK);
    if (s->vibDelayBlocks == 0) s->vibDelayBlocks = 1;
    for (uint32_t i = 0; i < 6; i++)
        s->metInc[i] = freqToInc(s, METALLIC_FREQS[i]);
    resetSynth(s);

    Hook *hook = flint->addShutdownHook(exec, s, FlintAPI::System::free);
    if (hook == NULL) {
        FlintAPI::System::free(s);
        return -1;
    }

    return (jlong)(int64_t)hook;
}

jvoid NativeMidiSynth_Send(FNIEnv *env, jobject obj, jint msg) {
    MidiSynth *s = getSynth(env, obj);
    if (s != NULL)
        sendMessage(s, (uint32_t)msg);
}

jint NativeMidiSynth_Render(FNIEnv *env, jobject obj, jbyteArray b, jint off, jint len) {
    if (b == NULL) {
        env->throwNew(env->findClass("java/lang/NullPointerException"));
        return -1;
    }
    if (!CheckArrayIndexSize(env, b, off, len)) return -1;
    MidiSynth *s = getSynth(env, obj);
    if (s == NULL) return -1;
    return (jint)renderSynth(s, &b->getData()[off], (uint32_t)len >> 1);
}

jvoid NativeMidiSynth_Reset(FNIEnv *env, jobject obj) {
    MidiSynth *s = getSynth(env, obj);
    if (s != NULL)
        resetSynth(s);
}

jvoid NativeMidiSynth_SetPitch(FNIEnv *env, jobject obj, jint milliSemitones) {
    MidiSynth *s = getSynth(env, obj);
    if (s != NULL)
        setPitch(s, milliSemitones);
}

jvoid NativeMidiSynth_Close0(FNIEnv *env, jobject obj) {
    JMidiSynth *synth = (JMidiSynth *)obj;
    Hook *hook = (Hook *)synth->getHandle();
    if (hook != (Hook *)-1) {
        void *handle = hook->getHandle();
        ((FExec *)env)->getFlint()->removeShutdownHook(hook);
        FlintAPI::System::free(handle);
        synth->setHandle(-1);
    }
}
