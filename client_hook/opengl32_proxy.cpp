#include <windows.h>
#pragma comment(lib, "user32.lib")
#include <cmath>
#include <cstdio>
#include <cstring>
#include <fstream>
#include <mutex>
#include <sstream>
#include <string>
#include <unordered_map>
#include <unordered_set>
#include <vector>

#include "opengl32_table.h"

typedef unsigned int GLuint;
typedef int GLsizei;
typedef int GLint;
typedef unsigned int GLenum;
typedef char GLchar;

#define GL_TRIANGLES                 0x0004
#define GL_TRIANGLE_STRIP            0x0005
#define GL_PATCHES                   0x000E
#define GL_PATCH_VERTICES            0x8E72
#define GL_VERTEX_SHADER             0x8B31
#define GL_FRAGMENT_SHADER           0x8B30
#define GL_TESS_EVALUATION_SHADER    0x8E87
#define GL_TESS_CONTROL_SHADER       0x8E88
#define GL_COMPILE_STATUS            0x8B81
#define GL_LINK_STATUS               0x8B82
#define GL_INFO_LOG_LENGTH           0x8B84
#define GL_ARRAY_BUFFER              0x8892
#define GL_ELEMENT_ARRAY_BUFFER      0x8893
#define GL_STATIC_DRAW               0x88E4
#define GL_DYNAMIC_DRAW              0x88E8
#define GL_UNSIGNED_SHORT            0x1403
#define GL_DEPTH_TEST                0x0B71
#define GL_BLEND                     0x0BE2
#define GL_CULL_FACE                 0x0B44
#define GL_SRC_ALPHA                 0x0302
#define GL_ONE_MINUS_SRC_ALPHA       0x0303
#define GL_CURRENT_PROGRAM           0x8B8D
#define GL_VERTEX_ARRAY_BINDING      0x85B5
#define GL_ARRAY_BUFFER_BINDING      0x8894
#define GL_UNIFORM_BLOCK_BINDING     0x8A3F
#define GL_INVALID_INDEX             0xFFFFFFFFu
#define GL_TEXTURE_2D                0x0DE1
#define GL_TEXTURE_2D_ARRAY          0x8C1A
#define GL_TEXTURE_MAG_FILTER        0x2800
#define GL_TEXTURE_MIN_FILTER        0x2801
#define GL_TEXTURE_WRAP_S            0x2802
#define GL_TEXTURE_WRAP_T            0x2803
#define GL_LINEAR                    0x2601
#define GL_REPEAT                    0x2901
#define GL_CLAMP_TO_EDGE             0x812F
#define GL_RED                       0x1903
#define GL_RGBA                      0x1908
#define GL_R8                        0x8229
#define GL_RGBA16F                   0x881A
#define GL_UNSIGNED_BYTE             0x1401
#define GL_FLOAT                     0x1406
#define GL_UNPACK_ALIGNMENT          0x0CF5
#define GL_ACTIVE_TEXTURE            0x84E0
#define GL_TEXTURE0                  0x84C0
// Hytale uses texture units 0..17 (including 3D light-grid textures!). Use units 25..28 for zero collisions!
#define WS2_FFT_FOAM_TEX_UNIT        25
#define WS2_FFT_DISP_TEX_UNIT        26
#define WS2_FFT_GRAD_TEX_UNIT        27
#define WS2_SHORE_TEX_UNIT           28

typedef PROC (WINAPI *PFN_wglGetProcAddress)(LPCSTR);
typedef void (APIENTRY *PFN_glGenTextures)(GLsizei, GLuint*);
typedef void (APIENTRY *PFN_glBindTexture)(GLenum, GLuint);
typedef void (APIENTRY *PFN_glTexParameteri)(GLenum, GLenum, GLint);
typedef void (APIENTRY *PFN_glTexImage2D)(GLenum, GLint, GLint, GLsizei, GLsizei, GLint, GLenum, GLenum, const void*);
typedef void (APIENTRY *PFN_glTexImage3D)(GLenum, GLint, GLint, GLsizei, GLsizei, GLsizei, GLint, GLenum, GLenum, const void*);
typedef void (APIENTRY *PFN_glTexSubImage3D)(GLenum, GLint, GLint, GLint, GLint, GLsizei, GLsizei, GLsizei, GLenum, GLenum, const void*);
typedef void (APIENTRY *PFN_glPixelStorei)(GLenum, GLint);
typedef void (APIENTRY *PFN_glGetIntegerv)(GLenum, GLint*);
typedef void (APIENTRY *PFN_glActiveTexture)(GLenum);
typedef void (APIENTRY *PFN_glUniform1i)(GLint, GLint);
typedef void (APIENTRY *PFN_glUniform3f)(GLint, float, float, float);
typedef void (APIENTRY *PFN_glUniform4fv)(GLint, GLsizei, const float*);
typedef void (APIENTRY *PFN_glDrawElements)(GLenum, GLsizei, GLenum, const void*);
typedef void (APIENTRY *PFN_glDrawArrays)(GLenum, GLint, GLsizei);
typedef void (APIENTRY *PFN_glDrawRangeElements)(GLenum, GLuint, GLuint, GLsizei, GLenum, const void*);
typedef void (APIENTRY *PFN_glDrawRangeElementsBaseVertex)(GLenum, GLuint, GLuint, GLsizei, GLenum, const void*, GLint);
typedef void (APIENTRY *PFN_glDrawElementsBaseVertex)(GLenum, GLsizei, GLenum, const void*, GLint);
typedef void (APIENTRY *PFN_glDrawElementsInstanced)(GLenum, GLsizei, GLenum, const void*, GLsizei);
typedef void (APIENTRY *PFN_glDrawElementsInstancedBaseVertex)(GLenum, GLsizei, GLenum, const void*, GLsizei, GLint);
typedef void (APIENTRY *PFN_glMultiDrawElements)(GLenum, const GLsizei*, GLenum, const void* const*, GLsizei);
typedef void (APIENTRY *PFN_glMultiDrawElementsBaseVertex)(GLenum, const GLsizei*, GLenum, const void* const*, GLsizei, const GLint*);
typedef void (APIENTRY *PFN_glMultiDrawArrays)(GLenum, const GLint*, const GLsizei*, GLsizei);
typedef void (APIENTRY *PFN_glDrawElementsIndirect)(GLenum, GLenum, const void*);
typedef void (APIENTRY *PFN_glMultiDrawElementsIndirect)(GLenum, GLenum, const void*, GLsizei, GLsizei);
typedef void (APIENTRY *PFN_glDrawArraysIndirect)(GLenum, const void*);
typedef void (APIENTRY *PFN_glPatchParameteri)(GLenum, GLint);
typedef GLuint (APIENTRY *PFN_glCreateShader)(GLenum);
typedef void (APIENTRY *PFN_glDeleteShader)(GLuint);
typedef void (APIENTRY *PFN_glShaderSource)(GLuint, GLsizei, const GLchar* const*, const GLint*);
typedef void (APIENTRY *PFN_glCompileShader)(GLuint);
typedef void (APIENTRY *PFN_glGetShaderiv)(GLuint, GLenum, GLint*);
typedef void (APIENTRY *PFN_glGetShaderInfoLog)(GLuint, GLsizei, GLsizei*, GLchar*);
typedef void (APIENTRY *PFN_glAttachShader)(GLuint, GLuint);
typedef void (APIENTRY *PFN_glDetachShader)(GLuint, GLuint);
typedef void (APIENTRY *PFN_glLinkProgram)(GLuint);
typedef void (APIENTRY *PFN_glGetProgramiv)(GLuint, GLenum, GLint*);
typedef void (APIENTRY *PFN_glGetProgramInfoLog)(GLuint, GLsizei, GLsizei*, GLchar*);
typedef void (APIENTRY *PFN_glUseProgram)(GLuint);
typedef void (APIENTRY *PFN_glDeleteProgram)(GLuint);
typedef GLint (APIENTRY *PFN_glGetUniformLocation)(GLuint, const GLchar*);
typedef void (APIENTRY *PFN_glUniform1f)(GLint, float);
typedef void (APIENTRY *PFN_glBindFramebuffer)(GLenum, GLuint);
typedef GLuint (APIENTRY *PFN_glCreateProgram)(void);
typedef void (APIENTRY *PFN_glGenVertexArrays)(GLsizei, GLuint*);
typedef void (APIENTRY *PFN_glBindVertexArray)(GLuint);
typedef void (APIENTRY *PFN_glGenBuffers)(GLsizei, GLuint*);
typedef void (APIENTRY *PFN_glBindBuffer)(GLenum, GLuint);
typedef void (APIENTRY *PFN_glBufferData)(GLenum, ptrdiff_t, const void*, GLenum);
typedef void (APIENTRY *PFN_glBufferSubData)(GLenum, ptrdiff_t, ptrdiff_t, const void*);
typedef void (APIENTRY *PFN_glEnableVertexAttribArray)(GLuint);
typedef void (APIENTRY *PFN_glVertexAttribPointer)(GLuint, GLint, GLenum, unsigned char, GLsizei, const void*);
typedef void (APIENTRY *PFN_glVertexAttribDivisor)(GLuint, GLuint);
typedef void (APIENTRY *PFN_glDrawArraysInstanced)(GLenum, GLint, GLsizei, GLsizei);
typedef GLuint (APIENTRY *PFN_glGetUniformBlockIndex)(GLuint, const GLchar*);
typedef void (APIENTRY *PFN_glUniformBlockBinding)(GLuint, GLuint, GLuint);
typedef void (APIENTRY *PFN_glGetActiveUniformBlockiv)(GLuint, GLuint, GLenum, GLint*);
typedef void (APIENTRY *PFN_glGetIntegeri_v)(GLenum, GLuint, GLint*);
typedef void (APIENTRY *PFN_glBindBufferBase)(GLenum, GLuint, GLuint);
typedef void (APIENTRY *PFN_glGetBufferSubData)(GLenum, ptrdiff_t, ptrdiff_t, void*);
typedef void (APIENTRY *PFN_glGetFramebufferAttachmentParameteriv)(GLenum, GLenum, GLenum, GLint*);
typedef void (APIENTRY *PFN_glViewport)(GLint, GLint, GLsizei, GLsizei);
typedef void (APIENTRY *PFN_glEnable)(GLenum);
typedef void (APIENTRY *PFN_glDisable)(GLenum);
typedef void (APIENTRY *PFN_glDepthMask)(unsigned char);
typedef void (APIENTRY *PFN_glBlendFunc)(GLenum, GLenum);
typedef unsigned char (APIENTRY *PFN_glIsEnabled)(GLenum);

static HMODULE g_realGL = nullptr;
static PFN_wglGetProcAddress g_realWglGetProcAddress = nullptr;
static PFN_glDrawElements g_realGlDrawElements = nullptr;
static PFN_glDrawArrays g_realGlDrawArrays = nullptr;
static PFN_glDrawRangeElements g_realGlDrawRangeElements = nullptr;
static PFN_glDrawRangeElementsBaseVertex g_realGlDrawRangeElementsBaseVertex = nullptr;
static PFN_glDrawElementsBaseVertex g_realGlDrawElementsBaseVertex = nullptr;
static PFN_glDrawElementsInstanced g_realGlDrawElementsInstanced = nullptr;
static PFN_glDrawElementsInstancedBaseVertex g_realGlDrawElementsInstancedBaseVertex = nullptr;
static PFN_glMultiDrawElements g_realGlMultiDrawElements = nullptr;
static PFN_glMultiDrawElementsBaseVertex g_realGlMultiDrawElementsBaseVertex = nullptr;
static PFN_glMultiDrawArrays g_realGlMultiDrawArrays = nullptr;
static PFN_glDrawElementsIndirect g_realGlDrawElementsIndirect = nullptr;
static PFN_glMultiDrawElementsIndirect g_realGlMultiDrawElementsIndirect = nullptr;
static PFN_glDrawArraysIndirect g_realGlDrawArraysIndirect = nullptr;
static bool g_loggedFirstTessDraw = false;
static PFN_glPatchParameteri g_realGlPatchParameteri = nullptr;
static PFN_glCreateShader g_realGlCreateShader = nullptr;
static PFN_glDeleteShader g_realGlDeleteShader = nullptr;
static PFN_glShaderSource g_realGlShaderSource = nullptr;
static PFN_glCompileShader g_realGlCompileShader = nullptr;
static PFN_glGetShaderiv g_realGlGetShaderiv = nullptr;
static PFN_glGetShaderInfoLog g_realGlGetShaderInfoLog = nullptr;
static PFN_glAttachShader g_realGlAttachShader = nullptr;
static PFN_glDetachShader g_realGlDetachShader = nullptr;
static PFN_glLinkProgram g_realGlLinkProgram = nullptr;
static PFN_glGetProgramiv g_realGlGetProgramiv = nullptr;
static PFN_glGetProgramInfoLog g_realGlGetProgramInfoLog = nullptr;
static PFN_glUseProgram g_realGlUseProgram = nullptr;
static PFN_glDeleteProgram g_realGlDeleteProgram = nullptr;
static PFN_glGetUniformLocation g_realGlGetUniformLocation = nullptr;
static PFN_glUniform1f g_realGlUniform1f = nullptr;
static PFN_glBindFramebuffer g_realGlBindFramebuffer = nullptr;
static bool g_fbo0Seen = false;
static DWORD g_lastFrameLatchTick = 0;
static PFN_glUniform1i g_realGlUniform1i = nullptr;
static PFN_glUniform3f g_realGlUniform3f = nullptr;
static PFN_glUniform4fv g_realGlUniform4fv = nullptr;
static PFN_glActiveTexture g_realGlActiveTexture = nullptr;
static PFN_glGenTextures g_realGlGenTextures = nullptr;
static PFN_glBindTexture g_realGlBindTexture = nullptr;
static PFN_glTexParameteri g_realGlTexParameteri = nullptr;
static PFN_glTexImage2D g_realGlTexImage2D = nullptr;
static PFN_glTexImage3D g_realGlTexImage3D = nullptr;
static PFN_glTexSubImage3D g_realGlTexSubImage3D = nullptr;
static PFN_glPixelStorei g_realGlPixelStorei = nullptr;
static PFN_glGetIntegerv g_realGlGetIntegerv = nullptr;
static PFN_glCreateProgram g_realGlCreateProgram = nullptr;
static PFN_glGenVertexArrays g_realGlGenVertexArrays = nullptr;
static PFN_glBindVertexArray g_realGlBindVertexArray = nullptr;
static PFN_glGenBuffers g_realGlGenBuffers = nullptr;
static PFN_glBindBuffer g_realGlBindBuffer = nullptr;
static PFN_glBufferData g_realGlBufferData = nullptr;
static PFN_glBufferSubData g_realGlBufferSubData = nullptr;
static PFN_glEnableVertexAttribArray g_realGlEnableVertexAttribArray = nullptr;
static PFN_glVertexAttribPointer g_realGlVertexAttribPointer = nullptr;
static PFN_glVertexAttribDivisor g_realGlVertexAttribDivisor = nullptr;
static PFN_glDrawArraysInstanced g_realGlDrawArraysInstanced = nullptr;
static PFN_glGetUniformBlockIndex g_realGlGetUniformBlockIndex = nullptr;
static PFN_glUniformBlockBinding g_realGlUniformBlockBinding = nullptr;
static PFN_glGetActiveUniformBlockiv g_realGlGetActiveUniformBlockiv = nullptr;
static PFN_glGetIntegeri_v g_realGlGetIntegeri_v = nullptr;
static PFN_glBindBufferBase g_realGlBindBufferBase = nullptr;
static PFN_glGetBufferSubData g_realGlGetBufferSubData = nullptr;
static PFN_glGetFramebufferAttachmentParameteriv g_realGlGetFramebufferAttachmentParameteriv = nullptr;
static PFN_glViewport g_realGlViewport = nullptr;
static GLint g_waterFbo = 0;
static GLint g_waterVp[4] = { 0, 0, 0, 0 };
static GLint g_waterUbo = 0;
static int g_fboTraceState = 0; // 0=waiting, 1=tracing 1 frame, 2=done
static PFN_glEnable g_realGlEnable = nullptr;
static PFN_glDisable g_realGlDisable = nullptr;
static PFN_glDepthMask g_realGlDepthMask = nullptr;
static PFN_glBlendFunc g_realGlBlendFunc = nullptr;
static PFN_glIsEnabled g_realGlIsEnabled = nullptr;

// Live server-synced sea-state uniforms (polled from %APPDATA%\Hytale\ws2_live_state.txt & smoothly lerped)
// Default: Studio-tuned JONSWAP Storm preset (amp=1.15, lambda=0.82, speed=1.25)
static float g_targetAmpScale   = 1.15f;
static float g_targetSteepScale = 0.82f;
static float g_targetSpeedScale = 1.25f;
static float g_curAmpScale      = 1.15f;
static float g_curSteepScale    = 0.82f;
static float g_curSpeedScale    = 1.25f;
static float g_seaLevelY        = -9999.0f;
static float g_camShoreNorm     = 0.0f;
static double g_epochUnixSec    = 0.0;
static LARGE_INTEGER g_qpcFreq  = {};
static LARGE_INTEGER g_qpcStart = {};
static double g_unixAtQpcStart  = 0.0;
static bool g_qpcInitialized    = false;
static float g_latchedWs2Time   = 0.0f;
static bool  g_kbufferActive    = false;
static bool  g_loggedOit7       = false;
static bool  g_loggedOit6       = false;
static DWORD g_lastPollTick     = 0;
static DWORD g_lastLerpTick     = 0;
static std::string g_liveStatePath;
static std::string g_pilotKeysPath;
static int g_lastPilotKeyMask   = -1;
static DWORD g_lastKeyWriteTick = 0;

static void pollAndWritePilotKeys(DWORD now) {
    if (g_pilotKeysPath.empty()) return;
    int mask = 0;
    HWND fg = GetForegroundWindow();
    if (fg) {
        DWORD fgPid = 0;
        GetWindowThreadProcessId(fg, &fgPid);
        if (fgPid == GetCurrentProcessId()) {
            if (GetAsyncKeyState('W') & 0x8000) mask |= 1;
            if (GetAsyncKeyState('A') & 0x8000) mask |= 2;
            if (GetAsyncKeyState('S') & 0x8000) mask |= 4;
            if (GetAsyncKeyState('D') & 0x8000) mask |= 8;
            if (GetAsyncKeyState(VK_SHIFT) & 0x8000) mask |= 16;
        }
    }
    if (mask != g_lastPilotKeyMask || (now - g_lastKeyWriteTick) >= 500) {
        g_lastPilotKeyMask = mask;
        g_lastKeyWriteTick = now;
        std::ofstream ofs(g_pilotKeysPath, std::ios::trunc);
        if (ofs) {
            ofs << ((mask & 1) ? 1 : 0) << ' '
                << ((mask & 2) ? 1 : 0) << ' '
                << ((mask & 4) ? 1 : 0) << ' '
                << ((mask & 8) ? 1 : 0) << ' '
                << ((mask & 16) ? 1 : 0) << '\n';
        }
    }
}

static double currentSmoothUnixTimeSec() {
    if (!g_qpcInitialized) {
        QueryPerformanceFrequency(&g_qpcFreq);
        QueryPerformanceCounter(&g_qpcStart);
        FILETIME ft;
        GetSystemTimeAsFileTime(&ft);
        ULARGE_INTEGER uli;
        uli.LowPart = ft.dwLowDateTime;
        uli.HighPart = ft.dwHighDateTime;
        g_unixAtQpcStart = (static_cast<double>(uli.QuadPart) * 1.0e-7) - 11644473600.0;
        g_qpcInitialized = true;
    }
    LARGE_INTEGER nowQpc;
    QueryPerformanceCounter(&nowQpc);
    double elapsed = (g_qpcFreq.QuadPart > 0)
        ? static_cast<double>(nowQpc.QuadPart - g_qpcStart.QuadPart) / static_cast<double>(g_qpcFreq.QuadPart)
        : 0.0;
    return g_unixAtQpcStart + elapsed;
}

static float computeSmoothWs2Time() {
    double nowUnix = currentSmoothUnixTimeSec();
    if (g_epochUnixSec > 1000000000.0) {
        double dt = nowUnix - g_epochUnixSec;
        if (dt < 0.0) dt = 0.0;
        return static_cast<float>(dt);
    }
    // Smooth 0-based QPC clock (never raw GetTickCount() which loses float precision after days of uptime!)
    return static_cast<float>(nowUnix - g_unixAtQpcStart);
}

// 2D Shoreline SDF R8 texture state (polled from %APPDATA%\Hytale\ws2_shore_sdf.bin)
static std::string g_shoreSdfPath;
static std::string g_boatsPath;
static constexpr int WS2_MAX_BOATS = 8;
static int g_boatCount = 0;
static float g_boatPosYaw[WS2_MAX_BOATS * 4] = {};
static float g_boatPitchRoll[WS2_MAX_BOATS * 4] = {};
static DWORD g_lastBoatsPollTick = 0;

static std::string g_bodiesPath;
static constexpr int WS2_MAX_BODIES = 8;
static int g_bodyCount = 0;
static float g_bodyPosYaw[WS2_MAX_BODIES * 4] = {};       // xyz = pos, w = yaw
static float g_bodyRotHalfX[WS2_MAX_BODIES * 4] = {};     // x = pitch, y = roll, z = halfX, w = impactEnergy
static float g_bodyHalfYZVel[WS2_MAX_BODIES * 4] = {};    // x = halfY, y = halfZ, z = horizSpeed, w = vy
static float g_bodyVelXYZ[WS2_MAX_BODIES * 3] = {};
static DWORD g_lastBodiesPollTick = 0;
static GLuint g_shoreTexId = 0;
static float g_shoreOriginX = 0.0f;
static float g_shoreOriginZ = 0.0f;
static float g_shoreSize = 0.0f;
static std::vector<unsigned char> g_shorePixels;
static int g_shorePixelDim = 0;
static std::string g_capturedSceneDataBlock;
static GLuint g_lastWaterProgram = 0;
static GLuint g_sceneDataBinding = 0;
static bool g_waterDrawnThisFrame = false;
static bool g_sprayDrawnThisFrame = false;
static FILETIME g_lastSdfWriteTime = {};
static DWORD g_lastSdfPollTick = 0;

struct Ws2UniformLocs {
    GLint ampLoc = -1;
    GLint steepLoc = -1;
    GLint speedLoc = -1;
    GLint timeLoc = -1;
    GLint seaLevelLoc = -1;
    GLint uwAmpLoc = -1;
    GLint uwSteepLoc = -1;
    GLint uwSpeedLoc = -1;
    GLint uwTimeLoc = -1;
    GLint uwSeaLevelLoc = -1;
    GLint uwShoreNormLoc = -1;
    GLint shoreSdfLoc = -1;
    GLint shoreOriginSizeLoc = -1;
    GLint fftDispLoc = -1;
    GLint fftGradLoc = -1;
    GLint fftFoamLoc = -1;
    GLint boatCountLoc = -1;
    GLint boatPosYawLoc = -1;
    GLint boatPitchRollLoc = -1;
    GLint bodyCountLoc = -1;
    GLint bodyPosYawLoc = -1;
    GLint bodyRotHalfXLoc = -1;
    GLint bodyHalfYZVelLoc = -1;
    GLint oitParamsLoc = -1;
    bool hasAny() const {
        return ampLoc >= 0 || steepLoc >= 0 || speedLoc >= 0 || timeLoc >= 0 || seaLevelLoc >= 0 ||
               uwAmpLoc >= 0 || uwSteepLoc >= 0 || uwSpeedLoc >= 0 || uwTimeLoc >= 0 ||
               uwSeaLevelLoc >= 0 || uwShoreNormLoc >= 0 || shoreSdfLoc >= 0 || shoreOriginSizeLoc >= 0 ||
               fftDispLoc >= 0 || fftGradLoc >= 0 || fftFoamLoc >= 0;
    }
};
static std::unordered_map<GLuint, Ws2UniformLocs> g_ws2UniformPrograms;

static std::mutex g_mutex;
static std::string g_baseDir;

struct PatchedShaderInfo {
    std::string origSource;
    std::string label;
    bool isTessWaterVS = false;
    bool isWaterFS = false;
    bool isUnderwaterPatched = false;
    std::string sceneDataBlock; // Extracted verbatim from MapChunkVS for TES UBO compatibility
};

static std::unordered_map<GLuint, PatchedShaderInfo> g_patchedShaders;
static std::unordered_map<GLuint, std::vector<GLuint>> g_programShaders;
static std::unordered_set<GLuint> g_tessPrograms;
static thread_local GLuint g_currentProgram = 0;

static bool g_ws2DebugEnabled = false;
static bool g_ws2DebugChecked = false;

static bool isWs2DebugEnabled() {
    if (!g_ws2DebugChecked) {
        g_ws2DebugChecked = true;
        char val[16] = {};
        if (GetEnvironmentVariableA("WS2_DEBUG", val, sizeof(val)) > 0) {
            g_ws2DebugEnabled = (val[0] == '1' || val[0] == 't' || val[0] == 'T' || val[0] == 'y' || val[0] == 'Y');
        }
    }
    return g_ws2DebugEnabled;
}

static void ws2Log(const std::string& msg) {
    if (!isWs2DebugEnabled()) return;
    std::lock_guard<std::mutex> lock(g_mutex);
    std::ofstream ofs(g_baseDir + "\\ws2_hook.log", std::ios::app);
    if (ofs) {
        ofs << "[WaterSimV2-GL] " << msg << "\n";
    }
}

static std::string readTextFile(const std::string& path) {
    std::ifstream ifs(path, std::ios::binary);
    if (!ifs) return {};
    std::ostringstream ss;
    ss << ifs.rdbuf();
    return ss.str();
}

static void writeTextFile(const std::string& path, const std::string& content) {
    std::ofstream ofs(path, std::ios::binary);
    if (ofs) ofs << content;
}

static void ensureGLFuncs() {
    if (!g_realWglGetProcAddress) return;
    if (!g_realGlPatchParameteri) g_realGlPatchParameteri = reinterpret_cast<PFN_glPatchParameteri>(g_realWglGetProcAddress("glPatchParameteri"));
    if (!g_realGlCreateShader)    g_realGlCreateShader    = reinterpret_cast<PFN_glCreateShader>(g_realWglGetProcAddress("glCreateShader"));
    if (!g_realGlDeleteShader)    g_realGlDeleteShader    = reinterpret_cast<PFN_glDeleteShader>(g_realWglGetProcAddress("glDeleteShader"));
    if (!g_realGlGetShaderiv)     g_realGlGetShaderiv     = reinterpret_cast<PFN_glGetShaderiv>(g_realWglGetProcAddress("glGetShaderiv"));
    if (!g_realGlGetShaderInfoLog) g_realGlGetShaderInfoLog = reinterpret_cast<PFN_glGetShaderInfoLog>(g_realWglGetProcAddress("glGetShaderInfoLog"));
    if (!g_realGlDetachShader)    g_realGlDetachShader    = reinterpret_cast<PFN_glDetachShader>(g_realWglGetProcAddress("glDetachShader"));
    if (!g_realGlGetProgramiv)    g_realGlGetProgramiv    = reinterpret_cast<PFN_glGetProgramiv>(g_realWglGetProcAddress("glGetProgramiv"));
    if (!g_realGlGetProgramInfoLog) g_realGlGetProgramInfoLog = reinterpret_cast<PFN_glGetProgramInfoLog>(g_realWglGetProcAddress("glGetProgramInfoLog"));
    if (!g_realGlGetUniformLocation) g_realGlGetUniformLocation = reinterpret_cast<PFN_glGetUniformLocation>(g_realWglGetProcAddress("glGetUniformLocation"));
    if (!g_realGlUniform1f)       g_realGlUniform1f       = reinterpret_cast<PFN_glUniform1f>(g_realWglGetProcAddress("glUniform1f"));
    if (!g_realGlUniform1i)       g_realGlUniform1i       = reinterpret_cast<PFN_glUniform1i>(g_realWglGetProcAddress("glUniform1i"));
    if (!g_realGlUniform3f)       g_realGlUniform3f       = reinterpret_cast<PFN_glUniform3f>(g_realWglGetProcAddress("glUniform3f"));
    if (!g_realGlUniform4fv)      g_realGlUniform4fv      = reinterpret_cast<PFN_glUniform4fv>(g_realWglGetProcAddress("glUniform4fv"));
    if (!g_realGlActiveTexture)   g_realGlActiveTexture   = reinterpret_cast<PFN_glActiveTexture>(g_realWglGetProcAddress("glActiveTexture"));
    if (!g_realGlTexImage3D)      g_realGlTexImage3D      = reinterpret_cast<PFN_glTexImage3D>(g_realWglGetProcAddress("glTexImage3D"));
    if (!g_realGlTexSubImage3D)   g_realGlTexSubImage3D   = reinterpret_cast<PFN_glTexSubImage3D>(g_realWglGetProcAddress("glTexSubImage3D"));
    if (!g_realGlCreateProgram)   g_realGlCreateProgram   = reinterpret_cast<PFN_glCreateProgram>(g_realWglGetProcAddress("glCreateProgram"));
    if (!g_realGlGenVertexArrays) g_realGlGenVertexArrays = reinterpret_cast<PFN_glGenVertexArrays>(g_realWglGetProcAddress("glGenVertexArrays"));
    if (!g_realGlBindVertexArray) g_realGlBindVertexArray = reinterpret_cast<PFN_glBindVertexArray>(g_realWglGetProcAddress("glBindVertexArray"));
    if (!g_realGlGenBuffers)      g_realGlGenBuffers      = reinterpret_cast<PFN_glGenBuffers>(g_realWglGetProcAddress("glGenBuffers"));
    if (!g_realGlBindBuffer)      g_realGlBindBuffer      = reinterpret_cast<PFN_glBindBuffer>(g_realWglGetProcAddress("glBindBuffer"));
    if (!g_realGlBufferData)      g_realGlBufferData      = reinterpret_cast<PFN_glBufferData>(g_realWglGetProcAddress("glBufferData"));
    if (!g_realGlBufferSubData)   g_realGlBufferSubData   = reinterpret_cast<PFN_glBufferSubData>(g_realWglGetProcAddress("glBufferSubData"));
    if (!g_realGlEnableVertexAttribArray) g_realGlEnableVertexAttribArray = reinterpret_cast<PFN_glEnableVertexAttribArray>(g_realWglGetProcAddress("glEnableVertexAttribArray"));
    if (!g_realGlVertexAttribPointer)     g_realGlVertexAttribPointer     = reinterpret_cast<PFN_glVertexAttribPointer>(g_realWglGetProcAddress("glVertexAttribPointer"));
    if (!g_realGlVertexAttribDivisor)     g_realGlVertexAttribDivisor     = reinterpret_cast<PFN_glVertexAttribDivisor>(g_realWglGetProcAddress("glVertexAttribDivisor"));
    if (!g_realGlDrawArraysInstanced)     g_realGlDrawArraysInstanced     = reinterpret_cast<PFN_glDrawArraysInstanced>(g_realWglGetProcAddress("glDrawArraysInstanced"));
    if (!g_realGlGetUniformBlockIndex)    g_realGlGetUniformBlockIndex    = reinterpret_cast<PFN_glGetUniformBlockIndex>(g_realWglGetProcAddress("glGetUniformBlockIndex"));
    if (!g_realGlUniformBlockBinding)     g_realGlUniformBlockBinding     = reinterpret_cast<PFN_glUniformBlockBinding>(g_realWglGetProcAddress("glUniformBlockBinding"));
    if (!g_realGlGetActiveUniformBlockiv) g_realGlGetActiveUniformBlockiv = reinterpret_cast<PFN_glGetActiveUniformBlockiv>(g_realWglGetProcAddress("glGetActiveUniformBlockiv"));
    if (!g_realGlGetIntegeri_v)           g_realGlGetIntegeri_v           = reinterpret_cast<PFN_glGetIntegeri_v>(g_realWglGetProcAddress("glGetIntegeri_v"));
    if (!g_realGlBindBufferBase)          g_realGlBindBufferBase          = reinterpret_cast<PFN_glBindBufferBase>(g_realWglGetProcAddress("glBindBufferBase"));
    if (!g_realGlGetBufferSubData)        g_realGlGetBufferSubData        = reinterpret_cast<PFN_glGetBufferSubData>(g_realWglGetProcAddress("glGetBufferSubData"));
    if (!g_realGlGetFramebufferAttachmentParameteriv) g_realGlGetFramebufferAttachmentParameteriv = reinterpret_cast<PFN_glGetFramebufferAttachmentParameteriv>(g_realWglGetProcAddress("glGetFramebufferAttachmentParameteriv"));
    if (g_realGL) {
        if (!g_realGlViewport)  g_realGlViewport  = reinterpret_cast<PFN_glViewport>(GetProcAddress(g_realGL, "glViewport"));
        if (!g_realGlEnable)    g_realGlEnable    = reinterpret_cast<PFN_glEnable>(GetProcAddress(g_realGL, "glEnable"));
        if (!g_realGlDisable)   g_realGlDisable   = reinterpret_cast<PFN_glDisable>(GetProcAddress(g_realGL, "glDisable"));
        if (!g_realGlDepthMask) g_realGlDepthMask = reinterpret_cast<PFN_glDepthMask>(GetProcAddress(g_realGL, "glDepthMask"));
        if (!g_realGlBlendFunc) g_realGlBlendFunc = reinterpret_cast<PFN_glBlendFunc>(GetProcAddress(g_realGL, "glBlendFunc"));
        if (!g_realGlIsEnabled) g_realGlIsEnabled = reinterpret_cast<PFN_glIsEnabled>(GetProcAddress(g_realGL, "glIsEnabled"));
    }
}

// ============================================================================
// 3-Cascade 64x64 JONSWAP + Horvath Directional Spreading Tessendorf FFT Engine
// Deterministic 1:1 mirror of water_studio.html & WaveField.java (12,288 waves)
// ============================================================================
struct Ws2JonswapFftEngine {
    static constexpr int N = 64;
    static constexpr int LOG_N = 6;
    static constexpr int N2 = N * N;
    static constexpr int MASK = N - 1;

    struct Cascade {
        float L = 100.0f;
        float h0Re[N2] = {};
        float h0Im[N2] = {};
        float omega[N2] = {};
        float kxNorm[N2] = {};
        float kzNorm[N2] = {};
        float yRe[N2] = {};
        float yIm[N2] = {};
        float xzRe[N2] = {};
        float xzIm[N2] = {};
        float foamCur[N2] = {};
        float foamPrev[N2] = {};
    };

    bool initialized = false;
    int bitRev[N] = {};
    float twCos[LOG_N][N / 2] = {};
    float twSin[LOG_N][N / 2] = {};
    float tmpRe[N] = {};
    float tmpIm[N] = {};
    Cascade cascades[3];
    float dispAtlas[3 * N2 * 4] = {};
    float gradAtlas[3 * N2 * 4] = {};
    float foamAtlas[3 * N2 * 4] = {};
    GLuint dispTexId = 0;
    GLuint gradTexId = 0;
    GLuint foamTexId = 0;
    float lastEvalTime = -9999.0f;

    void init() {
        if (initialized) return;
        initialized = true;
        const float PI = 3.14159265358979323846f;
        for (int i = 0; i < N; i++) {
            int r = 0, x = i;
            for (int b = 0; b < LOG_N; b++) { r = (r << 1) | (x & 1); x >>= 1; }
            bitRev[i] = r;
        }
        for (int s = 0; s < LOG_N; s++) {
            int m = 1 << (s + 1);
            int half = m >> 1;
            float angStep = (2.0f * PI) / static_cast<float>(m);
            for (int j = 0; j < half; j++) {
                twCos[s][j] = std::cos(j * angStep);
                twSin[s][j] = std::sin(j * angStep);
            }
        }
        // Studio-tuned JONSWAP Storm spectrum: U10=17.5 m/s, Fetch=95 km, SwellAlign=0.42, Wind=28 deg, Prime L=179/43/19
        buildSpectra(17.5f, 95.0f, 0.42f, 28.0f, 179.0f, 43.0f, 19.0f);
    }

    void buildSpectra(float windSpeed, float fetchKm, float swellAlign, float windDeg, float L0, float L1, float L2) {
        const float PI = 3.14159265358979323846f;
        const float g = 9.81f;
        const float U10 = (windSpeed < 2.0f) ? 2.0f : windSpeed;
        const float F = (fetchKm * 1000.0f < 5000.0f) ? 5000.0f : (fetchKm * 1000.0f);
        const float windRad = windDeg * PI / 180.0f;

        const float alpha = 0.076f * std::pow((U10 * U10) / (g * F), 0.22f);
        const float omegaP = 22.0f * std::pow((g * g) / (U10 * F), 1.0f / 3.0f);
        const float gamma = 3.3f;

        const float Ls[3] = { L0, L1, L2 };
        const float kCut01 = (2.0f * PI) / ((L1 * 0.72f < 8.0f) ? 8.0f : (L1 * 0.72f));
        const float kCut12 = (2.0f * PI) / ((L2 * 0.62f < 2.0f) ? 2.0f : (L2 * 0.62f));
        const float kMins[3] = { 0.0001f, kCut01, kCut12 };
        const float kMaxs[3] = { kCut01, kCut12, (2.0f * PI) / 0.35f };
        const int half = N >> 1;

        for (int cIdx = 0; cIdx < 3; cIdx++) {
            Cascade& c = cascades[cIdx];
            c.L = Ls[cIdx];
            const float dk = (2.0f * PI) / c.L;

            // Mulberry32 deterministic PRNG (identical to water_studio.html & WaveField.java!)
            unsigned int seed = 0x9E3779B9u ^ (static_cast<unsigned int>(cIdx) * 0x85EBCA6Bu);
            auto nextRand = [&seed]() -> float {
                seed += 0x6D2B79F5u;
                unsigned int t = (seed ^ (seed >> 15)) * (1u | seed);
                t = (t + ((t ^ (t >> 7)) * (61u | t))) ^ t;
                return static_cast<float>(t ^ (t >> 14)) / 4294967296.0f;
            };

            float gaussRe[N2], gaussIm[N2];
            for (int i = 0; i < N2; i++) {
                float u1 = nextRand(); if (u1 < 1e-7f) u1 = 1e-7f;
                float u2 = nextRand();
                float r = std::sqrt(-2.0f * std::log(u1));
                gaussRe[i] = r * std::cos(2.0f * PI * u2);
                gaussIm[i] = r * std::sin(2.0f * PI * u2);
            }

            for (int iz = 0; iz < N; iz++) {
                int nz = (iz < half) ? iz : (iz - N);
                float kz = nz * dk;
                for (int ix = 0; ix < N; ix++) {
                    int nx = (ix < half) ? ix : (ix - N);
                    float kx = nx * dk;
                    int id = iz * N + ix;
                    float k = std::hypot(kx, kz);

                    if (k < kMins[cIdx] || k >= kMaxs[cIdx] || k < 1e-5f) {
                        c.h0Re[id] = 0.0f; c.h0Im[id] = 0.0f;
                        c.omega[id] = 0.0f; c.kxNorm[id] = 0.0f; c.kzNorm[id] = 0.0f;
                        continue;
                    }

                    float w = std::sqrt(g * k);
                    float dwdK = g / (2.0f * w);
                    c.omega[id] = w;
                    c.kxNorm[id] = kx / k;
                    c.kzNorm[id] = kz / k;

                    float wRatio = omegaP / w;
                    float pm = (alpha * g * g) / std::pow(w, 5.0f) * std::exp(-1.25f * std::pow(wRatio, 4.0f));
                    float sigma = (w <= omegaP) ? 0.07f : 0.09f;
                    float diff = w - omegaP;
                    float r = std::exp(-(diff * diff) / (2.0f * sigma * sigma * omegaP * omegaP));
                    float S = pm * std::pow(gamma, r);

                    float dTheta = std::atan2(kz, kx) - windRad;
                    while (dTheta > PI) dTheta -= 2.0f * PI;
                    while (dTheta < -PI) dTheta += 2.0f * PI;

                    float cosHalf = std::cos(0.5f * dTheta);
                    float wCap = (wRatio > 1.5f) ? 1.5f : wRatio;
                    float spreadExp = 2.5f + 14.0f * std::pow(wCap, 1.3f) * (0.45f + 1.65f * swellAlign);
                    if (spreadExp > 28.0f) spreadExp = 28.0f;
                    float normD = std::sqrt(spreadExp / PI) * 0.56f + 0.16f;
                    float D = normD * std::pow((cosHalf > 0.0f) ? cosHalf : 0.0f, 2.0f * spreadExp);
                    float backAng = (dTheta > 0.0f) ? (dTheta - PI) : (dTheta + PI);
                    float cosBack = std::cos(0.5f * backAng);
                    float backExp = (spreadExp < 6.0f) ? spreadExp : 6.0f;
                    D += 0.045f * normD * std::pow((cosBack > 0.0f) ? cosBack : 0.0f, 2.0f * backExp);

                    float damp = std::exp(-k * k * 0.0025f);
                    float spec = S * D * damp * (dwdK / k) * dk * dk;
                    if (spec < 0.0f) spec = 0.0f;
                    float amp = std::sqrt(2.0f * spec) * 0.70710678f;

                    c.h0Re[id] = gaussRe[id] * amp;
                    c.h0Im[id] = gaussIm[id] * amp;
                }
            }
        }
    }

    void ifft1D(float* re, float* im, int stride, int offset) {
        for (int i = 0; i < N; i++) {
            int src = offset + bitRev[i] * stride;
            tmpRe[i] = re[src];
            tmpIm[i] = im[src];
        }
        for (int s = 0; s < LOG_N; s++) {
            int m = 1 << (s + 1);
            int half = m >> 1;
            const float* cArr = twCos[s];
            const float* sArr = twSin[s];
            for (int k = 0; k < N; k += m) {
                for (int j = 0; j < half; j++) {
                    int i1 = k + j, i2 = i1 + half;
                    float wr = cArr[j], wi = sArr[j];
                    float tr = wr * tmpRe[i2] - wi * tmpIm[i2];
                    float ti = wr * tmpIm[i2] + wi * tmpRe[i2];
                    tmpRe[i2] = tmpRe[i1] - tr; tmpIm[i2] = tmpIm[i1] - ti;
                    tmpRe[i1] += tr;            tmpIm[i1] += ti;
                }
            }
        }
        for (int i = 0; i < N; i++) {
            int dst = offset + i * stride;
            re[dst] = tmpRe[i];
            im[dst] = tmpIm[i];
        }
    }

    void ifft2D(float* re, float* im) {
        for (int z = 0; z < N; z++) ifft1D(re, im, 1, z * N);
        for (int x = 0; x < N; x++) ifft1D(re, im, N, x);
    }

    void evaluateAndUpload(float simTime, float ampScale, float lambdaScale) {
        init();
        if (!g_realGlActiveTexture || !g_realGlGenTextures || !g_realGlBindTexture || !g_realGlTexImage3D || !g_realGlTexSubImage3D) {
            return;
        }

        bool needCompute = (std::fabs(simTime - lastEvalTime) > 1e-5f) || (dispTexId == 0);
        if (needCompute) {
            float dt = (lastEvalTime < -9000.0f) ? 0.016f : (simTime - lastEvalTime);
            if (dt < 0.0f) dt = 0.0f;
            if (dt > 0.05f) dt = 0.05f;
            lastEvalTime = simTime;

            // Persistent advected & progressively blurred foam (studio: decay=2.5s, blur=0.20, bias=0.24, wind=28 deg)
            const float lam = lambdaScale * ampScale;
            const float cWeights[3] = { 1.0f, 1.0f, 1.20f * 0.45f };
            const float driftVx = 0.882948f * 1.15f;
            const float driftVz = 0.469472f * 1.15f;
            const float decay = std::exp(-dt / 2.5f);
            float blurAmt = 0.20f * (dt * 14.0f);
            if (blurAmt > 0.20f) blurAmt = 0.20f;

            for (int cIdx = 0; cIdx < 3; cIdx++) {
                Cascade& c = cascades[cIdx];
                for (int iz = 0; iz < N; iz++) {
                    int izNeg = (N - iz) & MASK;
                    int row = iz * N, rowNeg = izNeg * N;
                    for (int ix = 0; ix < N; ix++) {
                        int ixNeg = (N - ix) & MASK;
                        int id = row + ix, idNeg = rowNeg + ixNeg;
                        float w = c.omega[id];
                        if (w == 0.0f) {
                            c.yRe[id] = 0.0f; c.yIm[id] = 0.0f;
                            c.xzRe[id] = 0.0f; c.xzIm[id] = 0.0f;
                            continue;
                        }
                        float wt = w * simTime;
                        float cs = std::cos(wt), sn = std::sin(wt);
                        float a1 = c.h0Re[id], b1 = c.h0Im[id];
                        float a2 = c.h0Re[idNeg], b2 = c.h0Im[idNeg];

                        float hr = (a1 + a2) * cs - (b1 + b2) * sn;
                        float hi = (a1 - a2) * sn + (b1 - b2) * cs;
                        c.yRe[id] = hr; c.yIm[id] = hi;

                        float nx = c.kxNorm[id], nz = c.kzNorm[id];
                        c.xzRe[id] = -nx * hi - nz * hr;
                        c.xzIm[id] =  nx * hr - nz * hi;
                    }
                }
                ifft2D(c.yRe, c.yIm);
                ifft2D(c.xzRe, c.xzIm);

                std::memcpy(c.foamPrev, c.foamCur, sizeof(c.foamCur));
                const float inv2dx = static_cast<float>(N) / (2.0f * c.L);
                const float advDx = (driftVx * dt * static_cast<float>(N)) / c.L;
                const float advDz = (driftVz * dt * static_cast<float>(N)) / c.L;
                const float cLam = lam * cWeights[cIdx];

                float* disp = dispAtlas + cIdx * N2 * 4;
                float* grad = gradAtlas + cIdx * N2 * 4;
                float* fRGBA = foamAtlas + cIdx * N2 * 4;
                for (int iz = 0; iz < N; iz++) {
                    int zp = ((iz + 1) & MASK) * N;
                    int zm = ((iz - 1) & MASK) * N;
                    int row = iz * N;
                    for (int ix = 0; ix < N; ix++) {
                        int xp = (ix + 1) & MASK;
                        int xm = (ix - 1) & MASK;
                        int id = row + ix;
                        int o = id * 4;

                        float dDx_dx = (c.xzRe[row + xp] - c.xzRe[row + xm]) * inv2dx;
                        float dDz_dz = (c.xzIm[zp + ix]  - c.xzIm[zm + ix])  * inv2dx;
                        float dDx_dz = (c.xzRe[zp + ix]  - c.xzRe[zm + ix])  * inv2dx;

                        disp[o]     = c.xzRe[id];
                        disp[o + 1] = c.yRe[id];
                        disp[o + 2] = c.xzIm[id];
                        disp[o + 3] = dDx_dz;

                        grad[o]     = (c.yRe[row + xp]  - c.yRe[row + xm])  * inv2dx;
                        grad[o + 1] = (c.yRe[zp + ix]   - c.yRe[zm + ix])   * inv2dx;
                        grad[o + 2] = dDx_dx;
                        grad[o + 3] = dDz_dz;

                        // Per-cascade Jacobian breaking trigger + persistent advected & blurred trail!
                        float jxxC = 1.0f + cLam * dDx_dx;
                        float jzzC = 1.0f + cLam * dDz_dz;
                        float jxzC = cLam * dDx_dz;
                        float jC = jxxC * jzzC - jxzC * jxzC;
                        float fresh = (0.24f + 0.54f - jC) * 2.5f;
                        if (fresh < 0.0f) fresh = 0.0f;
                        if (fresh > 1.0f) fresh = 1.0f;

                        float sx = static_cast<float>(ix) - advDx;
                        float sz = static_cast<float>(iz) - advDz;
                        int x0 = static_cast<int>(std::floor(sx));
                        int z0 = static_cast<int>(std::floor(sz));
                        float fx = sx - static_cast<float>(x0);
                        float fz = sz - static_cast<float>(z0);
                        int i00 = ((z0 & MASK) * N) + (x0 & MASK);
                        int i10 = ((z0 & MASK) * N) + ((x0 + 1) & MASK);
                        int i01 = (((z0 + 1) & MASK) * N) + (x0 & MASK);
                        int i11 = (((z0 + 1) & MASK) * N) + ((x0 + 1) & MASK);
                        float advVal = (c.foamPrev[i00] * (1.0f - fx) + c.foamPrev[i10] * fx) * (1.0f - fz)
                                     + (c.foamPrev[i01] * (1.0f - fx) + c.foamPrev[i11] * fx) * fz;
                        float nbrAvg = 0.25f * (c.foamPrev[row + xp] + c.foamPrev[row + xm] + c.foamPrev[zp + ix] + c.foamPrev[zm + ix]);
                        float diffused = (advVal * (1.0f - blurAmt) + nbrAvg * blurAmt) * decay;
                        float peakSeed = (diffused > fresh * 0.92f) ? diffused : (fresh * 0.92f);
                        float nextF = peakSeed + fresh * dt * 1.4f;
                        if (nextF > 1.25f) nextF = 1.25f;

                        c.foamCur[id] = nextF;
                        fRGBA[o]     = nextF;
                        fRGBA[o + 1] = fresh;
                        fRGBA[o + 2] = 0.0f;
                        fRGBA[o + 3] = 1.0f;
                    }
                }
            }
        }

        GLint prevActive = GL_TEXTURE0;
        if (g_realGlGetIntegerv) g_realGlGetIntegerv(GL_ACTIVE_TEXTURE, &prevActive);

        bool firstAlloc = (dispTexId == 0);
        if (firstAlloc) {
            g_realGlGenTextures(1, &dispTexId);
            g_realGlGenTextures(1, &gradTexId);
            g_realGlGenTextures(1, &foamTexId);
        }

        g_realGlActiveTexture(GL_TEXTURE0 + WS2_FFT_DISP_TEX_UNIT);
        g_realGlBindTexture(GL_TEXTURE_2D_ARRAY, dispTexId);
        if (firstAlloc) {
            if (g_realGlTexParameteri) {
                g_realGlTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
                g_realGlTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
                g_realGlTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_WRAP_S, GL_REPEAT);
                g_realGlTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_WRAP_T, GL_REPEAT);
            }
            g_realGlTexImage3D(GL_TEXTURE_2D_ARRAY, 0, GL_RGBA16F, N, N, 3, 0, GL_RGBA, GL_FLOAT, dispAtlas);
        } else if (needCompute) {
            g_realGlTexSubImage3D(GL_TEXTURE_2D_ARRAY, 0, 0, 0, 0, N, N, 3, GL_RGBA, GL_FLOAT, dispAtlas);
        }

        g_realGlActiveTexture(GL_TEXTURE0 + WS2_FFT_GRAD_TEX_UNIT);
        g_realGlBindTexture(GL_TEXTURE_2D_ARRAY, gradTexId);
        if (firstAlloc) {
            if (g_realGlTexParameteri) {
                g_realGlTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
                g_realGlTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
                g_realGlTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_WRAP_S, GL_REPEAT);
                g_realGlTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_WRAP_T, GL_REPEAT);
            }
            g_realGlTexImage3D(GL_TEXTURE_2D_ARRAY, 0, GL_RGBA16F, N, N, 3, 0, GL_RGBA, GL_FLOAT, gradAtlas);
        } else if (needCompute) {
            g_realGlTexSubImage3D(GL_TEXTURE_2D_ARRAY, 0, 0, 0, 0, N, N, 3, GL_RGBA, GL_FLOAT, gradAtlas);
        }

        g_realGlActiveTexture(GL_TEXTURE0 + WS2_FFT_FOAM_TEX_UNIT);
        g_realGlBindTexture(GL_TEXTURE_2D_ARRAY, foamTexId);
        if (firstAlloc) {
            if (g_realGlTexParameteri) {
                g_realGlTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
                g_realGlTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
                g_realGlTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_WRAP_S, GL_REPEAT);
                g_realGlTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_WRAP_T, GL_REPEAT);
            }
            g_realGlTexImage3D(GL_TEXTURE_2D_ARRAY, 0, GL_RGBA16F, N, N, 3, 0, GL_RGBA, GL_FLOAT, foamAtlas);
        } else if (needCompute) {
            g_realGlTexSubImage3D(GL_TEXTURE_2D_ARRAY, 0, 0, 0, 0, N, N, 3, GL_RGBA, GL_FLOAT, foamAtlas);
        }

        g_realGlActiveTexture(static_cast<GLenum>(prevActive));
    }
};
static Ws2JonswapFftEngine g_fftOcean;

// ============================================================================
// PATH B: Client-Side Procedural Wave-Conforming GPU Sea Spray (OpenGL 4.1)
// 1:1 port of Water Studio's 5-layer volumetric nose-pitching Crest Spray
// Curtains + Velocity-Stretched Ballistic Splash Flicks + Uphill Whitecap Scanner
// ============================================================================
struct Ws2GpuSeaSprayEngine {
    static constexpr int MAX_C = 220;
    static constexpr int MAX_F = 1000;

    bool initAttempted = false;
    bool ready = false;
    bool loggedFirstDraw = false;

    GLuint cProg = 0, cVao = 0, cVbo = 0, cMeshVbo = 0, cMeshEbo = 0;
    GLsizei cIdxCount = 0;
    GLint cLocDisp = -1, cLocAmp = -1, cLocLam = -1, cLocSurge = -1;

    GLuint fProg = 0, fVao = 0, fVbo = 0;

    // Curtain pool
    float cOx[MAX_C] = {}, cOy[MAX_C] = {}, cOz[MAX_C] = {};
    float cRx[MAX_C] = {}, cRz[MAX_C] = {}, cBx[MAX_C] = {}, cBz[MAX_C] = {};
    float cW[MAX_C]  = {}, cH[MAX_C]  = {}, cReach[MAX_C] = {};
    float cAge[MAX_C] = {}, cMaxAge[MAX_C] = {}, cSeed[MAX_C] = {};
    unsigned char cAlive[MAX_C] = {};
    int cCursor = 0;
    float cInstData[MAX_C * 12] = {};

    // Flick pool
    float fPx[MAX_F] = {}, fPy[MAX_F] = {}, fPz[MAX_F] = {};
    float fVx[MAX_F] = {}, fVy[MAX_F] = {}, fVz[MAX_F] = {};
    float fLen[MAX_F] = {}, fWid[MAX_F] = {};
    float fAge[MAX_F] = {}, fMaxAge[MAX_F] = {}, fSeed[MAX_F] = {};
    unsigned char fAlive[MAX_F] = {};
    int fCursor = 0;
    float fInstData[MAX_F * 10] = {};

    float lastTime = -9999.0f;
    float spawnAcc = 0.0f;
    unsigned int rngState = 0x13579BDFu;

    float rand01() {
        rngState += 0x6D2B79F5u;
        unsigned int t = (rngState ^ (rngState >> 15)) * (1u | rngState);
        t = (t + ((t ^ (t >> 7)) * (61u | t))) ^ t;
        return static_cast<float>(t ^ (t >> 14)) / 4294967296.0f;
    }

    static float smoothstepf(float e0, float e1, float x) {
        float t = (x - e0) / (e1 - e0);
        if (t < 0.0f) t = 0.0f;
        if (t > 1.0f) t = 1.0f;
        return t * t * (3.0f - 2.0f * t);
    }

    float sampleShoreNormCPU(float wx, float wz) const {
        if (g_shorePixelDim <= 1 || g_shorePixels.empty() || g_shoreSize <= 1.0f) return 1.0f;
        float u = (wx - g_shoreOriginX) / g_shoreSize;
        float v = (wz - g_shoreOriginZ) / g_shoreSize;
        if (u < 0.01f || u > 0.99f || v < 0.01f || v > 0.99f) return 1.0f;
        int ix = static_cast<int>(u * g_shorePixelDim);
        int iz = static_cast<int>(v * g_shorePixelDim);
        if (ix < 0) ix = 0; if (ix >= g_shorePixelDim) ix = g_shorePixelDim - 1;
        if (iz < 0) iz = 0; if (iz >= g_shorePixelDim) iz = g_shorePixelDim - 1;
        return static_cast<float>(g_shorePixels[static_cast<size_t>(iz) * g_shorePixelDim + ix]) / 255.0f;
    }

    void sampleCascadeCPU(int cIdx, float wx, float wz, float out[8]) const {
        constexpr int N = Ws2JonswapFftEngine::N;
        constexpr int MASK = Ws2JonswapFftEngine::MASK;
        float L = g_fftOcean.cascades[cIdx].L;
        int ix = static_cast<int>(std::floor((wx / L) * N)) & MASK;
        int iz = static_cast<int>(std::floor((wz / L) * N)) & MASK;
        int o = (cIdx * N * N + iz * N + ix) * 4;
        out[0] = g_fftOcean.dispAtlas[o];
        out[1] = g_fftOcean.dispAtlas[o + 1];
        out[2] = g_fftOcean.dispAtlas[o + 2];
        out[3] = g_fftOcean.dispAtlas[o + 3];
        out[4] = g_fftOcean.gradAtlas[o];
        out[5] = g_fftOcean.gradAtlas[o + 1];
        out[6] = g_fftOcean.gradAtlas[o + 2];
        out[7] = g_fftOcean.gradAtlas[o + 3];
    }

    GLuint compileStage(GLenum type, const std::string& src, const char* label) {
        GLuint sh = g_realGlCreateShader(type);
        const GLchar* ptr = src.c_str();
        GLint len = static_cast<GLint>(src.size());
        g_realGlShaderSource(sh, 1, &ptr, &len);
        g_realGlCompileShader(sh);
        GLint ok = 0;
        g_realGlGetShaderiv(sh, GL_COMPILE_STATUS, &ok);
        if (!ok) {
            GLint logLen = 0;
            g_realGlGetShaderiv(sh, GL_INFO_LOG_LENGTH, &logLen);
            std::string log(static_cast<size_t>(logLen > 0 ? logLen : 1), '\0');
            if (logLen > 0) g_realGlGetShaderInfoLog(sh, logLen, nullptr, log.data());
            ws2Log(std::string("SPRAY COMPILE FAILED (") + label + "):\n" + log);
            g_realGlDeleteShader(sh);
            return 0;
        }
        return sh;
    }

    GLuint linkSprayProgram(const std::string& vsSrc, const std::string& fsSrc, const char* label) {
        GLuint vs = compileStage(GL_VERTEX_SHADER, vsSrc, label);
        GLuint fs = compileStage(GL_FRAGMENT_SHADER, fsSrc, label);
        if (!vs || !fs) {
            if (vs) g_realGlDeleteShader(vs);
            if (fs) g_realGlDeleteShader(fs);
            return 0;
        }
        GLuint p = g_realGlCreateProgram();
        g_realGlAttachShader(p, vs);
        g_realGlAttachShader(p, fs);
        g_realGlLinkProgram(p);
        g_realGlDeleteShader(vs);
        g_realGlDeleteShader(fs);
        GLint ok = 0;
        g_realGlGetProgramiv(p, GL_LINK_STATUS, &ok);
        if (!ok) {
            GLint logLen = 0;
            g_realGlGetProgramiv(p, GL_INFO_LOG_LENGTH, &logLen);
            std::string log(static_cast<size_t>(logLen > 0 ? logLen : 1), '\0');
            if (logLen > 0) g_realGlGetProgramInfoLog(p, logLen, nullptr, log.data());
            ws2Log(std::string("SPRAY LINK FAILED (") + label + "):\n" + log);
            g_realGlDeleteProgram(p);
            return 0;
        }
        if (g_realGlGetUniformBlockIndex && g_realGlUniformBlockBinding) {
            GLuint blk = g_realGlGetUniformBlockIndex(p, "uboSceneDataBlock");
            if (blk != GL_INVALID_INDEX) {
                g_realGlUniformBlockBinding(p, blk, g_sceneDataBinding);
            }
        }
        return p;
    }

    bool ensureInit() {
        if (initAttempted) return ready;
        if (g_capturedSceneDataBlock.empty()) return false;
        ensureGLFuncs();
        if (!g_realGlCreateProgram || !g_realGlGenVertexArrays || !g_realGlBindVertexArray ||
            !g_realGlGenBuffers || !g_realGlBindBuffer || !g_realGlBufferData || !g_realGlBufferSubData ||
            !g_realGlEnableVertexAttribArray || !g_realGlVertexAttribPointer || !g_realGlVertexAttribDivisor ||
            !g_realGlDrawElementsInstanced || !g_realGlDrawArraysInstanced) {
            return false;
        }
        // Query the LIVE uboSceneDataBlock binding point from Hytale's water program at draw time
        // (Hytale calls glUniformBlockBinding AFTER glLinkProgram!)
        if (g_lastWaterProgram != 0 && g_realGlGetUniformBlockIndex && g_realGlGetActiveUniformBlockiv) {
            GLuint blk = g_realGlGetUniformBlockIndex(g_lastWaterProgram, "uboSceneDataBlock");
            if (blk != GL_INVALID_INDEX) {
                GLint bnd = 0;
                g_realGlGetActiveUniformBlockiv(g_lastWaterProgram, blk, GL_UNIFORM_BLOCK_BINDING, &bnd);
                g_sceneDataBinding = static_cast<GLuint>(bnd);
            }
        }
        initAttempted = true;

        std::string hdr = "#version 410 core\n" + g_capturedSceneDataBlock + "\n";

        std::string curtainVS = hdr + R"GLSL(
layout(location = 0) in vec3 aUVLayer;
layout(location = 1) in vec4 aOriginAge;
layout(location = 2) in vec4 aRidgeBlow;
layout(location = 3) in vec4 aDimsSeed;

uniform sampler2DArray uWs2SprayDisp;
uniform float uWs2SprayAmp;
uniform float uWs2SprayLam;
uniform float uWs2SpraySurge;

out vec2  vUV;
out float vAge;
out float vSeed;
out float vDist;
out float vHeightFrac;
out float vWidthM;
out float vLayer;

void main() {
    float u = aUVLayer.x;
    float v = aUVLayer.y;
    float layer = aUVLayer.z;
    float age = aOriginAge.w;
    float seed = aDimsSeed.w;

    vec2 ridgeDir = aRidgeBlow.xy;
    vec2 blowDir  = aRidgeBlow.zw;
    float width   = aDimsSeed.x;
    float height  = aDimsSeed.y;
    float reach   = aDimsSeed.z;

    vec2 centerXZ = aOriginAge.xz;
    vec4 c0 = texture(uWs2SprayDisp, vec3(centerXZ / 179.0, 0.0));
    vec4 c1 = texture(uWs2SprayDisp, vec3(centerXZ / 43.0, 1.0));
    float centerWaveY = (c0.y + c1.y) * uWs2SprayAmp;

    vec2 sampleXZ = centerXZ + ridgeDir * (u * width);
    vec4 d0 = texture(uWs2SprayDisp, vec3(sampleXZ / 179.0, 0.0));
    vec4 d1 = texture(uWs2SprayDisp, vec3(sampleXZ / 43.0, 1.0));
    float lam = uWs2SprayLam * uWs2SprayAmp;
    vec2 waveXZ = (d0.xz + d1.xz) * lam;
    float sampleWaveY = (d0.y + d1.y) * uWs2SprayAmp;
    float ridgeCurveY = clamp(sampleWaveY - centerWaveY, -0.55, 0.55);

    float endTaper = 1.0 - smoothstep(0.18, 0.50, abs(u));
    float grow = sin(min(1.0, age * 1.45) * 1.5707963);
    float vPos  = max(0.0, v);
    float vTail = min(0.0, v);

    float layerBlowOff    = layer * (0.52 + 0.62 * vPos);
    float layerHeightOff  = layer * (0.28 + 0.42 * vPos) * (0.45 + 0.55 * endTaper)
                          + (1.0 - abs(layer)) * 0.22 * sin(vPos * 3.14159);
    float layerCrossPitch = layer * 0.26 * (v + 0.25);

    float liftArc = sin(min(1.0, vPos * 1.45) * 1.5707963) * height * (0.65 + 0.55 * grow);
    float gravPlunge = vPos * vPos * (1.35 + 2.65 * age) * (0.55 + 0.45 * height);
    float gravArc = (liftArc - gravPlunge) + vTail * (1.15 * height + 0.40);
    float arcY = gravArc * (0.42 + 0.58 * endTaper) + layerHeightOff;

    float wholeDrift = age * uWs2SpraySurge;
    float wholeFall  = age * age * (1.95 + 0.45 * height);
    float localB = v * reach * (0.62 + 0.72 * age) + layerBlowOff;
    float localY = arcY;

    float pitch = age * 0.85;
    float cp = cos(pitch), sp = sin(pitch);
    float rotB =  localB * cp + localY * sp;
    float rotY = -localB * sp + localY * cp;
    float flutter = sin(u * 8.5 + seed * 17.0 + layer * 2.1 + age * 4.5) * 0.22 * max(0.0, v + 0.2);

    vec3 worldPos;
    worldPos.x = sampleXZ.x + waveXZ.x + blowDir.x * (wholeDrift + rotB) + ridgeDir.x * (flutter + layerCrossPitch);
    worldPos.z = sampleXZ.y + waveXZ.y + blowDir.y * (wholeDrift + rotB) + ridgeDir.y * (flutter + layerCrossPitch);
    worldPos.y = aOriginAge.y + ridgeCurveY - wholeFall + rotY;

    vec3 relPos = worldPos - CameraPositionAndIsUnderwater.xyz;
    vUV = vec2(u + 0.5, (v + 0.35) / 1.35);
    vAge = age;
    vSeed = seed + layer * 3.71;
    vDist = length(relPos);
    vHeightFrac = clamp(vPos, 0.0, 1.0);
    vWidthM = width;
    vLayer = layer;
    gl_Position = ViewProjectionMatrix * vec4(relPos, 1.0);
}
)GLSL";

        std::string curtainFS = hdr + R"GLSL(
in vec2  vUV;
in float vAge;
in float vSeed;
in float vDist;
in float vHeightFrac;
in float vWidthM;
in float vLayer;
out vec4 outColor;

float hash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.5);
    return fract(p.x * p.y);
}
float vnoise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash21(i), hash21(i + vec2(1.0, 0.0)), f.x),
        mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), f.x),
        f.y
    );
}
float fbm(vec2 p) {
    float s = 0.0, a = 0.55;
    for (int i = 0; i < 3; i++) { s += a * vnoise(p); p = p * 2.05 + vec2(13.1, 7.7); a *= 0.5; }
    return s;
}

void main() {
    float widthScale = max(0.5, vWidthM / 4.9);
    vec2 flowUV = vec2(vUV.x * 4.2 * widthScale * 2.65 + vSeed * 11.3, vUV.y * 1.65 - vAge * 1.55);
    float warp = fbm(flowUV * 1.35) * 0.48;
    float tendrils = fbm(vec2(flowUV.x + warp, flowUV.y * 2.2));
    float fineWisps = vnoise(vec2(flowUV.x * 2.8 - warp, flowUV.y * 4.0 - vAge * 2.1));
    float density = tendrils * 0.68 + fineWisps * 0.32;

    float contourJagged = (tendrils - 0.5) * 0.38;
    float uDist = abs(vUV.x - 0.5) * 2.0 + contourJagged * 0.45;
    float edgeU = 1.0 - smoothstep(0.45, 0.98, uDist);
    float edgeBottom = smoothstep(0.0, 0.34, vUV.y + contourJagged * 0.45);
    float edgeTop    = 1.0 - smoothstep(0.42, 0.98, vUV.y + contourJagged * 0.55);

    float shredThresh = 0.20 + vHeightFrac * 0.40 + vAge * 0.24;
    float mask = smoothstep(shredThresh - 0.18, shredThresh + 0.22, density) * edgeU * edgeBottom * edgeTop;

    float unfurlMask = 1.0 - smoothstep(vAge * 3.2 + 0.22, vAge * 3.2 + 0.55, vUV.y);
    float layerWeight = (abs(vLayer) < 0.25) ? 0.68 : ((abs(vLayer) < 0.75) ? 0.48 : 0.32);
    float life = smoothstep(0.0, 0.12, vAge) * smoothstep(1.0, 0.24, vAge);
    float alpha = clamp(mask * unfurlMask * life * layerWeight * 0.46, 0.0, 0.78);
    alpha *= (1.0 - smoothstep(140.0, 260.0, vDist));
    if (alpha < 0.01) discard;

    // Weather-adapted whitecap spray brightness strictly below Hytale's Bloom threshold (<= 0.90)
    float sunElev = clamp(SunLightDirection.y * 2.4 + 0.52, 0.35, 1.0);
    vec3 sunLive = clamp(SunLightColor.rgb, vec3(0.10), vec3(1.25));
    vec3 ambLive = clamp(mix(AmbientColorBack.rgb, AmbientFrontColorAndIntensity.rgb, 0.5), vec3(0.10), vec3(1.10));
    vec3 wLight  = clamp(sunLive * max(SunLightColor.a, 0.35) * 0.68 + ambLive * max(AmbientFrontColorAndIntensity.w, 0.25) * 0.45, vec3(0.18), vec3(1.15));
    float wLuma  = dot(wLight, vec3(0.299, 0.587, 0.114));
    vec3 wTint   = clamp(wLight / max(wLuma, 0.14), vec3(0.58), vec3(1.38));
    float sprayBright = clamp(sunElev * (0.50 + 0.55 * wLuma), 0.24, 1.0);

    vec3 whitecapMatch = mix(vec3(0.90, 0.94, 0.96), vec3(0.94, 0.95, 0.96) * wTint, 0.62) * sprayBright * 0.92;
    vec3 mistAqua      = mix(mix(vec3(0.62, 0.82, 0.86), clamp(FogFrontColor.rgb, vec3(0.15), vec3(0.90)), 0.42), vec3(0.86, 0.92, 0.95) * wTint, 0.45) * sprayBright * 0.88;
    float contactZone  = (1.0 - smoothstep(0.22, 0.68, vUV.y)) * (1.0 - smoothstep(0.15, 0.65, vAge));
    vec3 col = mix(mistAqua, whitecapMatch, clamp(contactZone * 0.85 + smoothstep(0.30, 0.80, tendrils) * 0.50, 0.0, 1.0));
    col = mix(col, clamp(FogFrontColor.rgb, vec3(0.08), vec3(0.88)), smoothstep(120.0, 250.0, vDist) * 0.50);
    col = min(col, vec3(0.90));

    outColor = vec4(col, alpha);
}
)GLSL";

        std::string flickVS = hdr + R"GLSL(
layout(location = 0) in vec4 aPosLen;
layout(location = 1) in vec4 aVelAge;
layout(location = 2) in vec2 aWidSeed;

out vec2  vUV;
out float vAge;
out float vSeed;
out float vDist;

void main() {
    float sx = ((gl_VertexID & 1) == 0) ? -1.0 : 1.0;
    float sy = ((gl_VertexID & 2) == 0) ? -1.0 : 1.0;
    vUV = vec2(sx * 0.5 + 0.5, sy * 0.5 + 0.5);
    vAge = aVelAge.w;
    vSeed = aWidSeed.y;

    vec3 relPos = aPosLen.xyz - CameraPositionAndIsUnderwater.xyz;
    vec3 vel = aVelAge.xyz;
    float spd = length(vel);
    vec3 velDir = (spd > 0.05) ? (vel / spd) : vec3(0.0, 1.0, 0.0);
    vec3 viewDir = normalize(-relPos);
    vec3 side = cross(viewDir, velDir);
    float sLen = length(side);
    side = (sLen > 1e-4) ? (side / sLen) : vec3(1.0, 0.0, 0.0);

    float camDist = length(relPos);
    // Distance-adaptive minimum size prevents distant splash flicks from dropping to sub-pixel dust!
    float lenScale = max(aPosLen.w * clamp(0.45 + spd * 0.14, 0.5, 1.8) * (1.0 - 0.35 * vAge), camDist * 0.028);
    float widScale = max(aWidSeed.x * (0.75 + 0.55 * vAge), camDist * 0.0085);

    vec3 finalRel = relPos + velDir * (sy * lenScale * 0.5) + side * (sx * widScale * 0.5);
    vDist = length(finalRel);
    gl_Position = ViewProjectionMatrix * vec4(finalRel, 1.0);
}
)GLSL";

        std::string flickFS = hdr + R"GLSL(
in vec2  vUV;
in float vAge;
in float vSeed;
in float vDist;
out vec4 outColor;

float hash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.5);
    return fract(p.x * p.y);
}
float vnoise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash21(i), hash21(i + vec2(1.0, 0.0)), f.x),
        mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), f.x),
        f.y
    );
}

void main() {
    float x = abs(vUV.x * 2.0 - 1.0);
    float y = vUV.y;
    float taper = smoothstep(0.0, 0.78, y) * smoothstep(1.0, 0.72, y);
    float n = vnoise(vec2(vUV.x * 3.5 + vSeed * 19.1, y * 5.2 - vAge * 4.0));
    float body = smoothstep(taper * (0.75 + 0.45 * n), taper * 0.15, x);
    float tailBreak = smoothstep(0.18 + (1.0 - y) * 0.45, 0.65, n + y * 0.45);
    float life = smoothstep(0.0, 0.10, vAge) * smoothstep(1.0, 0.25, vAge);

    float alpha = clamp(body * tailBreak * life * 0.72, 0.0, 0.85);
    alpha *= (1.0 - smoothstep(130.0, 240.0, vDist));
    if (alpha < 0.01) discard;

    // Weather-adapted crisp droplet brightness strictly below Hytale's Bloom threshold (<= 0.92)
    float sunElev = clamp(SunLightDirection.y * 2.4 + 0.52, 0.35, 1.0);
    vec3 sunLive = clamp(SunLightColor.rgb, vec3(0.10), vec3(1.25));
    vec3 ambLive = clamp(mix(AmbientColorBack.rgb, AmbientFrontColorAndIntensity.rgb, 0.5), vec3(0.10), vec3(1.10));
    vec3 wLight  = clamp(sunLive * max(SunLightColor.a, 0.35) * 0.68 + ambLive * max(AmbientFrontColorAndIntensity.w, 0.25) * 0.45, vec3(0.18), vec3(1.15));
    float wLuma  = dot(wLight, vec3(0.299, 0.587, 0.114));
    vec3 wTint   = clamp(wLight / max(wLuma, 0.14), vec3(0.58), vec3(1.38));
    float sprayBright = clamp(sunElev * (0.50 + 0.55 * wLuma), 0.24, 1.0);

    vec3 tailCol = mix(vec3(0.76, 0.88, 0.92), clamp(FogFrontColor.rgb, vec3(0.15), vec3(0.90)), 0.30) * mix(vec3(1.0), wTint, 0.50) * sprayBright * 0.90;
    vec3 headCol = vec3(0.92, 0.95, 0.97) * mix(vec3(1.0), wTint, 0.55) * sprayBright * 0.94;
    vec3 col = mix(tailCol, headCol, smoothstep(0.25, 0.88, y));
    col = mix(col, clamp(FogFrontColor.rgb, vec3(0.08), vec3(0.88)), smoothstep(120.0, 240.0, vDist) * 0.45);
    col = min(col, vec3(0.92));

    outColor = vec4(col, alpha);
}
)GLSL";

        cProg = linkSprayProgram(curtainVS, curtainFS, "WS2_SprayCurtain");
        fProg = linkSprayProgram(flickVS, flickFS, "WS2_SprayFlick");
        if (!cProg || !fProg) return false;

        cLocDisp  = g_realGlGetUniformLocation(cProg, "uWs2SprayDisp");
        cLocAmp   = g_realGlGetUniformLocation(cProg, "uWs2SprayAmp");
        cLocLam   = g_realGlGetUniformLocation(cProg, "uWs2SprayLam");
        cLocSurge = g_realGlGetUniformLocation(cProg, "uWs2SpraySurge");

        GLint prevVao = 0, prevVbo = 0;
        if (g_realGlGetIntegerv) {
            g_realGlGetIntegerv(GL_VERTEX_ARRAY_BINDING, &prevVao);
            g_realGlGetIntegerv(GL_ARRAY_BUFFER_BINDING, &prevVbo);
        }

        const int segU = 8, segV = 7, row = segU + 1;
        const int vertsPerLayer = (segU + 1) * (segV + 1);
        const float layers[5] = { -1.0f, -0.5f, 0.0f, 0.5f, 1.0f };
        std::vector<float> mVerts;
        std::vector<unsigned short> mIdx;
        for (int li = 0; li < 5; li++) {
            int baseV = li * vertsPerLayer;
            for (int iv = 0; iv <= segV; iv++) {
                float vVal = -0.35f + (static_cast<float>(iv) / segV) * 1.35f;
                for (int iu = 0; iu <= segU; iu++) {
                    mVerts.push_back(static_cast<float>(iu) / segU - 0.5f);
                    mVerts.push_back(vVal);
                    mVerts.push_back(layers[li]);
                }
            }
            for (int iv = 0; iv < segV; iv++) {
                for (int iu = 0; iu < segU; iu++) {
                    unsigned short a = static_cast<unsigned short>(baseV + iv * row + iu);
                    unsigned short b = static_cast<unsigned short>(a + 1);
                    unsigned short c = static_cast<unsigned short>(a + row);
                    unsigned short d = static_cast<unsigned short>(c + 1);
                    mIdx.push_back(a); mIdx.push_back(c); mIdx.push_back(b);
                    mIdx.push_back(b); mIdx.push_back(c); mIdx.push_back(d);
                }
            }
        }
        cIdxCount = static_cast<GLsizei>(mIdx.size());

        g_realGlGenVertexArrays(1, &cVao);
        g_realGlBindVertexArray(cVao);
        g_realGlGenBuffers(1, &cMeshVbo);
        g_realGlBindBuffer(GL_ARRAY_BUFFER, cMeshVbo);
        g_realGlBufferData(GL_ARRAY_BUFFER, static_cast<ptrdiff_t>(mVerts.size() * sizeof(float)), mVerts.data(), GL_STATIC_DRAW);
        g_realGlEnableVertexAttribArray(0);
        g_realGlVertexAttribPointer(0, 3, GL_FLOAT, 0, 0, nullptr);

        g_realGlGenBuffers(1, &cMeshEbo);
        g_realGlBindBuffer(GL_ELEMENT_ARRAY_BUFFER, cMeshEbo);
        g_realGlBufferData(GL_ELEMENT_ARRAY_BUFFER, static_cast<ptrdiff_t>(mIdx.size() * sizeof(unsigned short)), mIdx.data(), GL_STATIC_DRAW);

        g_realGlGenBuffers(1, &cVbo);
        g_realGlBindBuffer(GL_ARRAY_BUFFER, cVbo);
        g_realGlBufferData(GL_ARRAY_BUFFER, sizeof(cInstData), nullptr, GL_DYNAMIC_DRAW);
        for (int a = 0; a < 3; a++) {
            g_realGlEnableVertexAttribArray(1 + a);
            g_realGlVertexAttribPointer(1 + a, 4, GL_FLOAT, 0, 12 * sizeof(float), reinterpret_cast<const void*>(static_cast<uintptr_t>(a * 16)));
            g_realGlVertexAttribDivisor(1 + a, 1);
        }

        g_realGlGenVertexArrays(1, &fVao);
        g_realGlBindVertexArray(fVao);
        g_realGlGenBuffers(1, &fVbo);
        g_realGlBindBuffer(GL_ARRAY_BUFFER, fVbo);
        g_realGlBufferData(GL_ARRAY_BUFFER, sizeof(fInstData), nullptr, GL_DYNAMIC_DRAW);
        g_realGlEnableVertexAttribArray(0); g_realGlVertexAttribPointer(0, 4, GL_FLOAT, 0, 10 * sizeof(float), reinterpret_cast<const void*>(0));  g_realGlVertexAttribDivisor(0, 1);
        g_realGlEnableVertexAttribArray(1); g_realGlVertexAttribPointer(1, 4, GL_FLOAT, 0, 10 * sizeof(float), reinterpret_cast<const void*>(16)); g_realGlVertexAttribDivisor(1, 1);
        g_realGlEnableVertexAttribArray(2); g_realGlVertexAttribPointer(2, 2, GL_FLOAT, 0, 10 * sizeof(float), reinterpret_cast<const void*>(32)); g_realGlVertexAttribDivisor(2, 1);

        g_realGlBindVertexArray(static_cast<GLuint>(prevVao));
        g_realGlBindBuffer(GL_ARRAY_BUFFER, static_cast<GLuint>(prevVbo));

        ready = true;
        ws2Log("Path B GPU Sea Spray initialized cleanly (Curtain + Flicks, uboSceneDataBlock binding=" + std::to_string(g_sceneDataBinding) + ")");
        return true;
    }

    void spawnCurtain(float ox, float oy, float oz, float rx, float rz, float bx, float bz, float w, float h, float reach, float maxAge) {
        int i = cCursor; cCursor = (cCursor + 1) % MAX_C;
        cOx[i] = ox; cOy[i] = oy; cOz[i] = oz;
        cRx[i] = rx; cRz[i] = rz; cBx[i] = bx; cBz[i] = bz;
        cW[i] = w; cH[i] = h; cReach[i] = reach;
        cAge[i] = 0.0f; cMaxAge[i] = maxAge; cSeed[i] = rand01(); cAlive[i] = 1;
    }

    void spawnFlick(float x, float y, float z, float vx, float vy, float vz, float len, float wid, float maxAge) {
        int i = fCursor; fCursor = (fCursor + 1) % MAX_F;
        fPx[i] = x; fPy[i] = y; fPz[i] = z;
        fVx[i] = vx; fVy[i] = vy; fVz[i] = vz;
        fLen[i] = len; fWid[i] = wid;
        fAge[i] = 0.0f; fMaxAge[i] = maxAge; fSeed[i] = rand01(); fAlive[i] = 1;
    }

    void renderFrame(float simTime) {
        if (g_seaLevelY < -9000.0f || g_curAmpScale <= 0.15f || g_fftOcean.dispTexId == 0) return;
        if (!ensureInit()) return;

        float dt = (lastTime < -9000.0f) ? 0.016f : (simTime - lastTime);
        if (dt < 0.0f) dt = 0.0f;
        if (dt > 0.05f) dt = 0.05f;
        lastTime = simTime;

        const float wDirX = -0.882948f;
        const float wDirZ = -0.469472f;
        const float ampScale = g_curAmpScale;
        const float lam = g_curSteepScale * ampScale;
        const float windSpeed = 5.8f;
        const float sprayThresh = 0.16f;
        const float centerPlayerX = (g_shoreSize > 1.0f) ? (g_shoreOriginX + g_shoreSize * 0.5f) : 0.0f;
        const float centerPlayerZ = (g_shoreSize > 1.0f) ? (g_shoreOriginZ + g_shoreSize * 0.5f) : 0.0f;

        if (dt > 0.0f && g_shoreSize > 1.0f) {
            spawnAcc += dt * 95.0f * 2.20f;
            int attempts = static_cast<int>(spawnAcc);
            if (attempts > 90) attempts = 90;
            spawnAcc -= static_cast<float>(attempts);

            for (int a = 0; a < attempts; a++) {
                float ang = rand01() * 6.2831853f;
                float rad = 6.0f + std::sqrt(rand01()) * 125.0f;
                float wx = centerPlayerX + std::cos(ang) * rad;
                float wz = centerPlayerZ + std::sin(ang) * rad;

                float s0[8], s1[8], s2[8];
                for (int step = 0; step < 2; step++) {
                    sampleCascadeCPU(0, wx, wz, s0);
                    sampleCascadeCPU(1, wx, wz, s1);
                    float gx = (s0[4] + s1[4]) * 3.0f;
                    float gz = (s0[5] + s1[5]) * 3.0f;
                    if (gx > 4.0f) gx = 4.0f; if (gx < -4.0f) gx = -4.0f;
                    if (gz > 4.0f) gz = 4.0f; if (gz < -4.0f) gz = -4.0f;
                    wx += gx; wz += gz;
                }

                float shoreNorm = sampleShoreNormCPU(wx, wz);
                if (shoreNorm < 0.14f) continue;

                float dCamX = wx - centerPlayerX;
                float dCamZ = wz - centerPlayerZ;
                float distToCam = std::hypot(dCamX, dCamZ);
                float midFade  = 1.0f - smoothstepf(140.0f, 300.0f, distToCam);
                float chopFade = 1.0f - smoothstepf(22.0f, 68.0f, distToCam);

                float macroShoal = std::pow(smoothstepf(0.015625f, 1.0f, shoreNorm), 1.35f);
                float midShoal   = std::pow(smoothstepf(0.011f, 0.65f, shoreNorm), 1.15f);
                float chopShoal  = smoothstepf(0.00625f, 0.34375f, shoreNorm);
                float pinchShoal = smoothstepf(0.0234f, 0.72f, shoreNorm);
                float shorePin   = smoothstepf(0.0075f, 0.03f, shoreNorm);
                float w0 = macroShoal, w1 = midFade * midShoal, w2 = chopFade * chopShoal * 1.20f;

                sampleCascadeCPU(0, wx, wz, s0);
                sampleCascadeCPU(1, wx, wz, s1);
                sampleCascadeCPU(2, wx, wz, s2);

                float totalY = (s0[1] * w0 + s1[1] * w1 + s2[1] * w2) * ampScale;
                float baseLift = (6.20f * w0 + 1.85f * w1 + 0.60f * w2) * ampScale;
                float liftedY = totalY + baseLift;
                float sfK = 0.35f * macroShoal;
                float dispY = ((sfK > 0.001f) ? (0.5f * (liftedY + std::sqrt(liftedY * liftedY + sfK * sfK))) : (liftedY > 0.0f ? liftedY : 0.0f)) * shorePin;

                float w2J = w2 * 0.45f;
                float effLam = lam * pinchShoal;
                float jxx = 1.0f + effLam * (s0[6] * w0 + s1[6] * w1 + s2[6] * w2J);
                float jzz = 1.0f + effLam * (s0[7] * w0 + s1[7] * w1 + s2[7] * w2J);
                float jxz =        effLam * (s0[3] * w0 + s1[3] * w1 + s2[3] * w2J);
                float fresh = (0.24f + 0.48f - (jxx * jzz - jxz * jxz)) * 2.1f;
                if (fresh < sprayThresh || totalY < 0.40f) continue;

                float sx = (s0[4] * w0 + s1[4] * w1) * ampScale;
                float sz = (s0[5] * w0 + s1[5] * w1) * ampScale;
                float bx = wDirX - sx * 0.25f;
                float bz = wDirZ - sz * 0.25f;
                if (bx * wDirX + bz * wDirZ < 0.35f) { bx = wDirX; bz = wDirZ; }
                float bLen = std::hypot(bx, bz);
                if (bLen > 1e-4f) { bx /= bLen; bz /= bLen; }
                float rx = -bz, rz = bx;

                float leftSpan = 1.0f, rightSpan = 1.0f;
                for (int dirSign = -1; dirSign <= 1; dirSign += 2) {
                    float span = 1.0f;
                    for (int st = 1; st <= 10; st++) {
                        float tx = wx + rx * (dirSign * st * 1.5f);
                        float tz = wz + rz * (dirSign * st * 1.5f);
                        float t0[8], t1[8];
                        sampleCascadeCPU(0, tx, tz, t0);
                        sampleCascadeCPU(1, tx, tz, t1);
                        float tDy = (t0[1] * w0 + t1[1] * w1) * ampScale;
                        float tjxx = 1.0f + effLam * (t0[6] * w0 + t1[6] * w1);
                        float tjzz = 1.0f + effLam * (t0[7] * w0 + t1[7] * w1);
                        float tjxz =        effLam * (t0[3] * w0 + t1[3] * w1);
                        float tFresh = (0.24f + 0.48f - (tjxx * tjzz - tjxz * tjxz)) * 2.1f;
                        if (tDy < totalY * 0.45f || tFresh < sprayThresh * 0.55f) break;
                        span = st * 1.5f;
                    }
                    if (dirSign < 0) leftSpan = span; else rightSpan = span;
                }
                float shift = (rightSpan - leftSpan) * 0.5f;
                float cx = wx + rx * shift;
                float cz = wz + rz * shift;
                float measuredW = leftSpan + rightSpan;
                if (measuredW < 1.8f) measuredW = 1.8f;
                if (measuredW > 22.0f) measuredW = 22.0f;
                float worldCrestY = g_seaLevelY + dispY;

                float fCap = (0.75f + fresh < 1.4f) ? (0.75f + fresh) : 1.4f;
                spawnCurtain(cx, worldCrestY, cz, rx, rz, bx, bz,
                             measuredW, 1.35f * (0.75f + 0.50f * rand01()) * fCap,
                             5.2f * (0.80f + 0.45f * rand01()), 0.95f + 0.45f * rand01());

                float dx = (s0[0] * w0 + s1[0] * w1 + s2[0] * w2) * effLam * shorePin;
                float dz = (s0[2] * w0 + s1[2] * w1 + s2[2] * w2) * effLam * shorePin;
                int nFlicks = static_cast<int>(measuredW * 0.65f + 0.5f);
                if (nFlicks < 2) nFlicks = 2; if (nFlicks > 10) nFlicks = 10;
                for (int f = 0; f < nFlicks; f++) {
                    float along = (rand01() - 0.5f) * measuredW * 0.82f;
                    float ws = windSpeed * (1.55f + 0.75f * rand01());
                    float up = 2.4f * (0.55f + 0.55f * rand01());
                    spawnFlick(cx + dx + rx * along, worldCrestY + 0.10f, cz + dz + rz * along,
                               bx * ws + (rand01() - 0.5f) * 1.1f, up, bz * ws + (rand01() - 0.5f) * 1.1f,
                               0.60f * (0.70f + 0.60f * rand01()), 0.12f * (0.75f + 0.50f * rand01()),
                               0.48f + 0.34f * rand01());
                }
            }
        }

        // Draft Physics-Object Water Interaction Splashes (windward wave-slap spray + bucking/impact splashes!)
        if (dt > 0.0f && g_bodyCount > 0) {
            for (int bi = 0; bi < g_bodyCount; bi++) {
                float bx = g_bodyPosYaw[bi * 4 + 0];
                float by = g_bodyPosYaw[bi * 4 + 1];
                float bz = g_bodyPosYaw[bi * 4 + 2];
                float byaw = g_bodyPosYaw[bi * 4 + 3];
                float hx = g_bodyRotHalfX[bi * 4 + 2];
                float impact = g_bodyRotHalfX[bi * 4 + 3];
                float hy = g_bodyHalfYZVel[bi * 4 + 0];
                float hz = g_bodyHalfYZVel[bi * 4 + 1];
                float cutoutMode = g_bodyHalfYZVel[bi * 4 + 3];

                // Oriented hull horizontal axes so splashes hug elongated & tapered hulls (e.g. Pirate Sloop)
                float sy = std::sin(byaw), cy = std::cos(byaw);
                float rightX = cy, rightZ = -sy;
                float fwdX = -sy, fwdZ = -cy;
                float effHx = (cutoutMode > 1.5f) ? (hx * 0.78f) : hx;
                float effHz = (cutoutMode > 1.5f) ? (hz * 0.88f) : hz;
                float wRight = wDirX * rightX + wDirZ * rightZ;
                float wFwd   = wDirX * fwdX   + wDirZ * fwdZ;
                float windRad  = std::hypot(wRight * effHx, wFwd * effHz);
                float spanRad  = std::hypot(wFwd * effHx, wRight * effHz);

                // Sample local wave height at the body's windward (wave-facing) side
                float windX = bx - wDirX * windRad;
                float windZ = bz - wDirZ * windRad;
                float s0[8], s1[8], s2[8];
                sampleCascadeCPU(0, windX, windZ, s0);
                sampleCascadeCPU(1, windX, windZ, s1);
                sampleCascadeCPU(2, windX, windZ, s2);
                float shoreNorm = sampleShoreNormCPU(bx, bz);
                float macroShoal = std::pow(smoothstepf(0.015625f, 1.0f, shoreNorm), 1.35f);
                float midShoal   = std::pow(smoothstepf(0.011f, 0.65f, shoreNorm), 1.15f);
                float chopShoal  = smoothstepf(0.00625f, 0.34375f, shoreNorm);
                float shorePin   = smoothstepf(0.0075f, 0.03f, shoreNorm);
                float w0 = macroShoal, w1 = midShoal, w2 = chopShoal * 1.20f;
                float totalY = (s0[1] * w0 + s1[1] * w1 + s2[1] * w2) * ampScale;
                float baseLift = (6.20f * w0 + 1.85f * w1 + 0.60f * w2) * ampScale;
                float liftedY = totalY + baseLift;
                float sfK = 0.35f * macroShoal;
                float dispY = ((sfK > 0.001f) ? (0.5f * (liftedY + std::sqrt(liftedY * liftedY + sfK * sfK))) : (liftedY > 0.0f ? liftedY : 0.0f)) * shorePin;
                float waveY = g_seaLevelY + dispY;

                bool inWater = (waveY > by - hy * 1.05f && waveY < by + hy * 1.6f);
                if (!inWater) continue;

                // 1. Directional wave-slap spray on the windward face (Water Studio tuned!)
                float waveSlope = std::hypot((s0[4] * w0 + s1[4] * w1) * ampScale, (s0[5] * w0 + s1[5] * w1) * ampScale);
                float slapRate = (0.35f + waveSlope * 2.2f + impact * 1.2f) * (0.25f + 0.75f * shoreNorm) * 0.40f;
                if (rand01() < dt * 26.0f * slapRate) {
                    float rx = -wDirZ, rz = wDirX;
                    float along = (rand01() - 0.5f) * spanRad * 1.85f;
                    float px = windX + rx * along;
                    float pz = windZ + rz * along;
                    float py = waveY + 0.08f;
                    float spraySpd = 1.2f * (0.65f + 0.70f * rand01() + waveSlope * 0.65f);
                    float sideFan = (along / ((spanRad > 0.5f) ? spanRad : 0.5f)) * 0.4f * (0.6f + 0.8f * rand01());
                    spawnFlick(px, py, pz,
                        wDirX * spraySpd + rx * sideFan,
                        0.7f * (0.65f + 0.70f * rand01()),
                        wDirZ * spraySpd + rz * sideFan,
                        0.60f * 0.85f * (0.70f + 0.60f * rand01()),
                        0.12f * 0.85f * (0.75f + 0.50f * rand01()),
                        0.38f + 0.28f * rand01());
                }
                if (rand01() < dt * 3.5f * slapRate) {
                    float rx = -wDirZ, rz = wDirX;
                    spawnCurtain(windX, waveY - 0.05f, windZ, rx, rz, wDirX, wDirZ,
                        spanRad * 1.65f,
                        0.70f * 0.50f * (0.80f + 0.45f * rand01()),
                        3.60f * 0.50f * (0.55f + 0.35f * rand01()),
                        0.48f + 0.26f * rand01());
                }

                // 2. Bucking / slamming radial impact splashes (Water Studio tuned, oriented to hull perimeter!)
                if (impact > 0.16f) {
                    float impNorm = (impact - 0.16f) / 0.84f;
                    if (impNorm > 1.0f) impNorm = 1.0f;
                    float rawB = dt * 65.0f * impNorm * 0.45f;
                    int burstCount = static_cast<int>(rawB) + (rand01() < (rawB - std::floor(rawB)) ? 1 : 0);
                    if (burstCount > 6) burstCount = 6;
                    for (int k = 0; k < burstCount; k++) {
                        float ang = rand01() * 6.2831853f;
                        float ca = std::cos(ang), sa = std::sin(ang);
                        float scale = 0.88f + 0.20f * rand01();
                        float offX = (rightX * ca * effHx + fwdX * sa * effHz) * scale;
                        float offZ = (rightZ * ca * effHx + fwdZ * sa * effHz) * scale;
                        float outLen = std::hypot(offX, offZ);
                        float outX = (outLen > 0.01f) ? (offX / outLen) : ca;
                        float outZ = (outLen > 0.01f) ? (offZ / outLen) : sa;
                        float px = bx + offX;
                        float pz = bz + offZ;
                        float outSpd = 1.2f * (0.60f + 0.80f * rand01()) * (0.60f + 0.80f * impNorm);
                        float upSpd  = 1.0f * (0.60f + 0.80f * rand01()) * (0.60f + 0.80f * impNorm);
                        spawnFlick(px, waveY + 0.12f, pz,
                            outX * outSpd + wDirX * 0.45f, upSpd, outZ * outSpd + wDirZ * 0.45f,
                            0.60f * 0.75f * (0.75f + 0.55f * rand01()),
                            0.12f * 0.75f * (0.80f + 0.50f * rand01()),
                            0.42f + 0.32f * rand01());
                    }
                    if (rand01() < dt * 5.5f * impNorm * 0.45f) {
                        float ang = rand01() * 6.2831853f;
                        float ca = std::cos(ang), sa = std::sin(ang);
                        float offX = (rightX * ca * effHx + fwdX * sa * effHz) * 0.92f;
                        float offZ = (rightZ * ca * effHx + fwdZ * sa * effHz) * 0.92f;
                        float outLen = std::hypot(offX, offZ);
                        float outX = (outLen > 0.01f) ? (offX / outLen) : ca;
                        float outZ = (outLen > 0.01f) ? (offZ / outLen) : sa;
                        float rx = -outZ, rz = outX;
                        spawnCurtain(bx + offX, waveY, bz + offZ,
                            rx, rz, outX, outZ,
                            ((effHx < effHz) ? effHx : effHz) * 1.45f,
                            0.70f * 0.60f * (0.90f + 0.60f * impNorm),
                            3.60f * 0.60f * (0.45f + 0.45f * impNorm),
                            0.45f + 0.28f * rand01());
                    }
                }
            }
        }

        int cCount = 0;
        for (int i = 0; i < MAX_C; i++) {
            if (!cAlive[i]) continue;
            cAge[i] += dt;
            if (cAge[i] >= cMaxAge[i]) { cAlive[i] = 0; continue; }
            int o = cCount * 12;
            cInstData[o] = cOx[i]; cInstData[o+1] = cOy[i]; cInstData[o+2] = cOz[i]; cInstData[o+3] = cAge[i] / cMaxAge[i];
            cInstData[o+4] = cRx[i]; cInstData[o+5] = cRz[i]; cInstData[o+6] = cBx[i]; cInstData[o+7] = cBz[i];
            cInstData[o+8] = cW[i]; cInstData[o+9] = cH[i]; cInstData[o+10] = cReach[i]; cInstData[o+11] = cSeed[i];
            cCount++;
        }

        int fCount = 0;
        float drag = std::exp(-0.22f * dt);
        for (int i = 0; i < MAX_F; i++) {
            if (!fAlive[i]) continue;
            fAge[i] += dt;
            if (fAge[i] >= fMaxAge[i]) { fAlive[i] = 0; continue; }
            fVx[i] = fVx[i] * drag + wDirX * (windSpeed * 0.85f) * dt;
            fVz[i] = fVz[i] * drag + wDirZ * (windSpeed * 0.85f) * dt;
            fVy[i] -= 7.0f * dt;
            fPx[i] += fVx[i] * dt; fPy[i] += fVy[i] * dt; fPz[i] += fVz[i] * dt;
            int o = fCount * 10;
            fInstData[o] = fPx[i]; fInstData[o+1] = fPy[i]; fInstData[o+2] = fPz[i]; fInstData[o+3] = fLen[i];
            fInstData[o+4] = fVx[i]; fInstData[o+5] = fVy[i]; fInstData[o+6] = fVz[i]; fInstData[o+7] = fAge[i] / fMaxAge[i];
            fInstData[o+8] = fWid[i]; fInstData[o+9] = fSeed[i];
            fCount++;
        }

        if (cCount == 0 && fCount == 0) return;

        GLint prevProg = 0, prevVao = 0, prevVbo = 0, prevActive = GL_TEXTURE0;
        GLint sprayFbo = 0, sprayVp[4] = { 0, 0, 0, 0 }, sprayUbo = 0;
        if (g_realGlGetIntegerv) {
            g_realGlGetIntegerv(GL_CURRENT_PROGRAM, &prevProg);
            g_realGlGetIntegerv(GL_VERTEX_ARRAY_BINDING, &prevVao);
            g_realGlGetIntegerv(GL_ARRAY_BUFFER_BINDING, &prevVbo);
            g_realGlGetIntegerv(GL_ACTIVE_TEXTURE, &prevActive);
            g_realGlGetIntegerv(0x8CA6 /*GL_DRAW_FRAMEBUFFER_BINDING*/, &sprayFbo);
            g_realGlGetIntegerv(0x0BA2 /*GL_VIEWPORT*/, sprayVp);
        }
        if (g_realGlGetIntegeri_v) {
            g_realGlGetIntegeri_v(0x8A28 /*GL_UNIFORM_BUFFER_BINDING*/, g_sceneDataBinding, &sprayUbo);
        }
        bool reboundUbo = false;
        if (g_waterUbo > 0 && sprayUbo != g_waterUbo && g_realGlBindBufferBase) {
            g_realGlBindBufferBase(0x8A11 /*GL_UNIFORM_BUFFER*/, g_sceneDataBinding, static_cast<GLuint>(g_waterUbo));
            reboundUbo = true;
        }
        unsigned char prevDepth = g_realGlIsEnabled ? g_realGlIsEnabled(GL_DEPTH_TEST) : 1;
        unsigned char prevBlend = g_realGlIsEnabled ? g_realGlIsEnabled(GL_BLEND) : 0;
        unsigned char prevCull  = g_realGlIsEnabled ? g_realGlIsEnabled(GL_CULL_FACE) : 0;

        if (g_realGlEnable) { g_realGlEnable(GL_DEPTH_TEST); g_realGlEnable(GL_BLEND); }
        if (g_realGlDisable) g_realGlDisable(GL_CULL_FACE);
        if (g_realGlDepthMask) g_realGlDepthMask(0);
        if (g_realGlBlendFunc) g_realGlBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);

        if (cCount > 0) {
            g_realGlUseProgram(cProg);
            g_realGlActiveTexture(GL_TEXTURE0 + WS2_FFT_DISP_TEX_UNIT);
            g_realGlBindTexture(GL_TEXTURE_2D_ARRAY, g_fftOcean.dispTexId);
            if (cLocDisp  >= 0) g_realGlUniform1i(cLocDisp, WS2_FFT_DISP_TEX_UNIT);
            if (cLocAmp   >= 0) g_realGlUniform1f(cLocAmp, ampScale);
            if (cLocLam   >= 0) g_realGlUniform1f(cLocLam, g_curSteepScale);
            if (cLocSurge >= 0) g_realGlUniform1f(cLocSurge, windSpeed * 1.75f + 5.2f * 0.50f);

            g_realGlBindVertexArray(cVao);
            g_realGlBindBuffer(GL_ARRAY_BUFFER, cVbo);
            g_realGlBufferSubData(GL_ARRAY_BUFFER, 0, static_cast<ptrdiff_t>(cCount * 12 * sizeof(float)), cInstData);
            g_realGlDrawElementsInstanced(GL_TRIANGLES, cIdxCount, GL_UNSIGNED_SHORT, nullptr, cCount);
        }

        if (fCount > 0) {
            g_realGlUseProgram(fProg);
            g_realGlBindVertexArray(fVao);
            g_realGlBindBuffer(GL_ARRAY_BUFFER, fVbo);
            g_realGlBufferSubData(GL_ARRAY_BUFFER, 0, static_cast<ptrdiff_t>(fCount * 10 * sizeof(float)), fInstData);
            g_realGlDrawArraysInstanced(GL_TRIANGLE_STRIP, 0, 4, fCount);
        }

        if (!loggedFirstDraw) {
            loggedFirstDraw = true;
            GLint depthType = 0;
            if (g_realGlGetFramebufferAttachmentParameteriv) {
                g_realGlGetFramebufferAttachmentParameteriv(0x8CA9 /*GL_DRAW_FRAMEBUFFER*/, 0x8D00 /*GL_DEPTH_ATTACHMENT*/, 0x8CD0 /*GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE*/, &depthType);
            }
            float camPos[4] = { 0, 0, 0, 0 };
            float vpMat[16] = {};
            if (g_waterUbo > 0 && g_realGlBindBuffer && g_realGlGetBufferSubData) {
                GLint prevUbo = 0;
                if (g_realGlGetIntegerv) g_realGlGetIntegerv(0x8A28 /*GL_UNIFORM_BUFFER_BINDING*/, &prevUbo);
                g_realGlBindBuffer(0x8A11 /*GL_UNIFORM_BUFFER*/, static_cast<GLuint>(g_waterUbo));
                g_realGlGetBufferSubData(0x8A11, 256, 64, vpMat);
                g_realGlGetBufferSubData(0x8A11, 528, 16, camPos);
                g_realGlBindBuffer(0x8A11, static_cast<GLuint>(prevUbo));
            }
            char diag[512];
            std::snprintf(diag, sizeof(diag),
                "SPRAY DIAG: waterFbo=%d waterVp=%dx%d waterUbo=%d | sprayFbo=%d sprayVp=%dx%d sprayUbo=%d depthType=0x%X | seaY=%.2f cam=(%.1f,%.1f,%.1f) vp00=%.3f vp11=%.3f vp33=%.3f c0=(%.1f,%.1f,%.1f)",
                g_waterFbo, g_waterVp[2], g_waterVp[3], g_waterUbo,
                sprayFbo, sprayVp[2], sprayVp[3], sprayUbo, depthType,
                g_seaLevelY, camPos[0], camPos[1], camPos[2], vpMat[0], vpMat[5], vpMat[15],
                (cCount > 0 ? cInstData[0] : 0.0f), (cCount > 0 ? cInstData[1] : 0.0f), (cCount > 0 ? cInstData[2] : 0.0f));
            ws2Log(diag);
            ws2Log("First Path B GPU Sea Spray rendered (curtains=" + std::to_string(cCount) + " flicks=" + std::to_string(fCount) + ")");
        }

        if (reboundUbo && g_realGlBindBufferBase) {
            g_realGlBindBufferBase(0x8A11 /*GL_UNIFORM_BUFFER*/, g_sceneDataBinding, static_cast<GLuint>(sprayUbo));
        }

        if (g_realGlDepthMask) g_realGlDepthMask(1);
        if (!prevDepth && g_realGlDisable) g_realGlDisable(GL_DEPTH_TEST);
        if (!prevBlend && g_realGlDisable) g_realGlDisable(GL_BLEND);
        if (prevCull && g_realGlEnable) g_realGlEnable(GL_CULL_FACE);
        g_realGlActiveTexture(static_cast<GLenum>(prevActive));
        g_realGlBindVertexArray(static_cast<GLuint>(prevVao));
        g_realGlBindBuffer(GL_ARRAY_BUFFER, static_cast<GLuint>(prevVbo));
        g_realGlUseProgram(static_cast<GLuint>(prevProg));
    }
};
static Ws2GpuSeaSprayEngine g_gpuSeaSpray;

static void pollAndUploadShoreSdfTexture() {
    if (g_shoreSdfPath.empty() || !g_realGlActiveTexture || !g_realGlGenTextures || !g_realGlBindTexture || !g_realGlTexImage2D) {
        return;
    }

    DWORD now = GetTickCount();
    bool needUpload = false;
    bool isRgba = false;
    std::vector<unsigned char> pixels;
    int ox = 0, oz = 0, sz = 0;

    if (now - g_lastSdfPollTick >= 300) {
        g_lastSdfPollTick = now;
        WIN32_FILE_ATTRIBUTE_DATA fad = {};
        if (GetFileAttributesExA(g_shoreSdfPath.c_str(), GetFileExInfoStandard, &fad)) {
            if (fad.ftLastWriteTime.dwLowDateTime != g_lastSdfWriteTime.dwLowDateTime ||
                fad.ftLastWriteTime.dwHighDateTime != g_lastSdfWriteTime.dwHighDateTime) {
                std::ifstream ifs(g_shoreSdfPath, std::ios::binary);
                if (ifs) {
                    int hdr[3] = {};
                    ifs.read(reinterpret_cast<char*>(hdr), 12);
                    if (ifs.gcount() == 12 && hdr[2] > 0 && hdr[2] <= 512) {
                        ox = hdr[0];
                        oz = hdr[1];
                        sz = hdr[2];
                        size_t cellCount = static_cast<size_t>(sz) * static_cast<size_t>(sz);
                        size_t payloadBytes = (fad.nFileSizeLow >= 12 + cellCount * 4) ? (cellCount * 4) : cellCount;
                        isRgba = (payloadBytes == cellCount * 4);
                        pixels.resize(payloadBytes);
                        ifs.read(reinterpret_cast<char*>(pixels.data()), static_cast<std::streamsize>(pixels.size()));
                        if (ifs.gcount() == static_cast<std::streamsize>(pixels.size())) {
                            g_lastSdfWriteTime = fad.ftLastWriteTime;
                            needUpload = true;
                        }
                    }
                }
            }
        }
    }

    if (!needUpload && g_shoreTexId == 0) {
        return;
    }

    GLint prevActive = GL_TEXTURE0;
    if (g_realGlGetIntegerv) g_realGlGetIntegerv(GL_ACTIVE_TEXTURE, &prevActive);
    g_realGlActiveTexture(GL_TEXTURE0 + WS2_SHORE_TEX_UNIT);

    if (g_shoreTexId == 0) {
        g_realGlGenTextures(1, &g_shoreTexId);
    }
    g_realGlBindTexture(GL_TEXTURE_2D, g_shoreTexId);

    if (needUpload) {
        if (g_realGlPixelStorei) g_realGlPixelStorei(GL_UNPACK_ALIGNMENT, 1);
        if (g_realGlTexParameteri) {
            g_realGlTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
            g_realGlTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            g_realGlTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            g_realGlTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        }
        if (isRgba) {
            g_realGlTexImage2D(GL_TEXTURE_2D, 0, 0x8058 /*GL_RGBA8*/, sz, sz, 0, GL_RGBA, GL_UNSIGNED_BYTE, pixels.data());
            size_t cellCount = static_cast<size_t>(sz) * static_cast<size_t>(sz);
            g_shorePixels.resize(cellCount);
            for (size_t i = 0; i < cellCount; i++) {
                g_shorePixels[i] = pixels[i * 4];
            }
        } else {
            g_realGlTexImage2D(GL_TEXTURE_2D, 0, GL_R8, sz, sz, 0, GL_RED, GL_UNSIGNED_BYTE, pixels.data());
            g_shorePixels = std::move(pixels);
        }
        g_shoreOriginX = static_cast<float>(ox);
        g_shoreOriginZ = static_cast<float>(oz);
        g_shoreSize = static_cast<float>(sz);
        g_shorePixelDim = sz;
    }

    g_realGlActiveTexture(static_cast<GLenum>(prevActive));
}

static FILETIME g_lastBoatsFileTime = {};
static FILETIME g_lastBodiesFileTime = {};
static FILETIME g_lastLiveStateFileTime = {};

static bool ws2FileModifiedSince(const std::string& path, FILETIME& lastFt) {
    WIN32_FILE_ATTRIBUTE_DATA fad;
    if (!GetFileAttributesExA(path.c_str(), GetFileExInfoStandard, &fad)) {
        return false;
    }
    if (fad.ftLastWriteTime.dwLowDateTime == lastFt.dwLowDateTime &&
        fad.ftLastWriteTime.dwHighDateTime == lastFt.dwHighDateTime) {
        return false;
    }
    lastFt = fad.ftLastWriteTime;
    return true;
}

static void advanceWs2FrameState() {
    DWORD now = GetTickCount();
    g_latchedWs2Time = computeSmoothWs2Time();
    pollAndWritePilotKeys(now);
    // Keep 256x256 shoreline SDF synced once per frame (throttled internally to 300ms + FILETIME check)
    // so sailing away from spawn always updates coastal shoaling & beach surf!
    pollAndUploadShoreSdfTexture();

    // Poll live boat hull poses (~60Hz, zero file I/O when unchanged via FILETIME check!)
    if (g_boatsPath.empty()) {
        char appData[MAX_PATH] = {};
        if (GetEnvironmentVariableA("APPDATA", appData, MAX_PATH) > 0) {
            g_boatsPath = std::string(appData) + "\\Hytale\\ws2_boats.txt";
        }
    }
    if (!g_boatsPath.empty() && now - g_lastBoatsPollTick >= 16) {
        g_lastBoatsPollTick = now;
        if (ws2FileModifiedSince(g_boatsPath, g_lastBoatsFileTime)) {
            std::ifstream bfs(g_boatsPath);
            if (bfs) {
                int cnt = 0;
                float bx = 0, by = 0, bz = 0, byaw = 0, bpitch = 0, broll = 0;
                while (cnt < WS2_MAX_BOATS && (bfs >> bx >> by >> bz >> byaw >> bpitch >> broll)) {
                    g_boatPosYaw[cnt * 4 + 0] = bx;
                    g_boatPosYaw[cnt * 4 + 1] = by;
                    g_boatPosYaw[cnt * 4 + 2] = bz;
                    g_boatPosYaw[cnt * 4 + 3] = byaw;
                    g_boatPitchRoll[cnt * 4 + 0] = bpitch;
                    g_boatPitchRoll[cnt * 4 + 1] = broll;
                    g_boatPitchRoll[cnt * 4 + 2] = 0.0f;
                    g_boatPitchRoll[cnt * 4 + 3] = 0.0f;
                    cnt++;
                }
                g_boatCount = cnt;
            }
        }
    }

    // Poll live floating physics objects (~60Hz, zero file I/O when unchanged via FILETIME check!)
    if (g_bodiesPath.empty()) {
        char appData[MAX_PATH] = {};
        if (GetEnvironmentVariableA("APPDATA", appData, MAX_PATH) > 0) {
            g_bodiesPath = std::string(appData) + "\\Hytale\\ws2_bodies.txt";
        }
    }
    if (!g_bodiesPath.empty() && now - g_lastBodiesPollTick >= 16) {
        g_lastBodiesPollTick = now;
        if (ws2FileModifiedSince(g_bodiesPath, g_lastBodiesFileTime)) {
            std::ifstream pfs(g_bodiesPath);
            if (pfs) {
                int cnt = 0;
                float px, py, pz, pyaw, ppitch, proll, hx, hy, hz, vx, vy, vz, imp, hollow = 0.0f;
                while (cnt < WS2_MAX_BODIES && (pfs >> px >> py >> pz >> pyaw >> ppitch >> proll >> hx >> hy >> hz >> vx >> vy >> vz >> imp >> hollow)) {
                    g_bodyPosYaw[cnt * 4 + 0]    = px;
                    g_bodyPosYaw[cnt * 4 + 1]    = py;
                    g_bodyPosYaw[cnt * 4 + 2]    = pz;
                    g_bodyPosYaw[cnt * 4 + 3]    = pyaw;
                    g_bodyRotHalfX[cnt * 4 + 0]  = ppitch;
                    g_bodyRotHalfX[cnt * 4 + 1]  = proll;
                    g_bodyRotHalfX[cnt * 4 + 2]  = hx;
                    g_bodyRotHalfX[cnt * 4 + 3]  = imp;
                    g_bodyHalfYZVel[cnt * 4 + 0] = hy;
                    g_bodyHalfYZVel[cnt * 4 + 1] = hz;
                    g_bodyHalfYZVel[cnt * 4 + 2] = std::hypot(vx, vz);
                    g_bodyHalfYZVel[cnt * 4 + 3] = hollow;
                    g_bodyVelXYZ[cnt * 3 + 0]    = vx;
                    g_bodyVelXYZ[cnt * 3 + 1]    = vy;
                    g_bodyVelXYZ[cnt * 3 + 2]    = vz;
                    cnt++;
                }
                g_bodyCount = cnt;
            }
        }
    }

    // Poll live sea-state file at most once every 200ms (zero file I/O when unchanged!)
    if (now - g_lastPollTick >= 200 && !g_liveStatePath.empty()) {
        g_lastPollTick = now;
        if (ws2FileModifiedSince(g_liveStatePath, g_lastLiveStateFileTime)) {
            std::ifstream ifs(g_liveStatePath);
            if (ifs) {
                float a = g_targetAmpScale, s = g_targetSteepScale, sp = g_targetSpeedScale;
                if (ifs >> a >> s >> sp) {
                    g_targetAmpScale = a;
                    g_targetSteepScale = s;
                    g_targetSpeedScale = sp;
                    float seaY = -9999.0f;
                    double ep = 0.0;
                    if (ifs >> seaY >> ep) {
                        if (seaY > -9000.0f) g_seaLevelY = seaY;
                        if (ep > 1000000000.0) g_epochUnixSec = ep;
                        float csn = g_camShoreNorm;
                        if (ifs >> csn) {
                            g_camShoreNorm = csn;
                        }
                    }
                }
            }
        }
    }

    // Smoothly interpolate toward target preset (~2 second ocean transition!)
    float dtSec = (g_lastLerpTick == 0) ? 0.016f : ((now - g_lastLerpTick) * 0.001f);
    if (dtSec > 0.0f) {
        g_lastLerpTick = now;
        float alpha = 1.0f - std::exp(-2.2f * (dtSec > 0.25f ? 0.25f : dtSec));
        g_curAmpScale   += (g_targetAmpScale   - g_curAmpScale)   * alpha;
        g_curSteepScale += (g_targetSteepScale - g_curSteepScale) * alpha;
        g_curSpeedScale += (g_targetSpeedScale - g_curSpeedScale) * alpha;
    }
    g_lastFrameLatchTick = now;
}

static void pollAndUploadLiveSeaState(GLuint prog, bool allowStateAdvance) {
    if (allowStateAdvance) {
        advanceWs2FrameState();
    }

    ensureGLFuncs();
    if (!g_realGlUniform1f) return;
    Ws2UniformLocs locs;
    {
        std::lock_guard<std::mutex> lock(g_mutex);
        auto it = g_ws2UniformPrograms.find(prog);
        if (it == g_ws2UniformPrograms.end()) return;
        locs = it->second;
    }

    // Use bit-identical per-frame latched time & sea state across Pass 1 (OIT_KBUFFER_KEYS) and Pass 2 (OIT_KBUFFER)!
    float ws2Time = g_latchedWs2Time;

    if (locs.ampLoc         >= 0) g_realGlUniform1f(locs.ampLoc,         g_curAmpScale);
    if (locs.steepLoc       >= 0) g_realGlUniform1f(locs.steepLoc,       g_curSteepScale);
    if (locs.speedLoc       >= 0) g_realGlUniform1f(locs.speedLoc,       g_curSpeedScale);
    if (locs.timeLoc        >= 0) g_realGlUniform1f(locs.timeLoc,        ws2Time);
    if (locs.seaLevelLoc    >= 0) g_realGlUniform1f(locs.seaLevelLoc,    g_seaLevelY);
    if (locs.uwAmpLoc       >= 0) g_realGlUniform1f(locs.uwAmpLoc,       g_curAmpScale);
    if (locs.uwSteepLoc     >= 0) g_realGlUniform1f(locs.uwSteepLoc,     g_curSteepScale);
    if (locs.uwSpeedLoc     >= 0) g_realGlUniform1f(locs.uwSpeedLoc,     g_curSpeedScale);
    if (locs.uwTimeLoc      >= 0) g_realGlUniform1f(locs.uwTimeLoc,      ws2Time);
    if (locs.uwSeaLevelLoc  >= 0) g_realGlUniform1f(locs.uwSeaLevelLoc,  g_seaLevelY);
    if (locs.uwShoreNormLoc >= 0) g_realGlUniform1f(locs.uwShoreNormLoc, g_camShoreNorm);

    if (locs.shoreSdfLoc >= 0 || locs.shoreOriginSizeLoc >= 0) {
        if (allowStateAdvance || g_shoreTexId == 0) {
            pollAndUploadShoreSdfTexture();
        }
        if (locs.shoreSdfLoc >= 0 && g_realGlUniform1i) {
            g_realGlUniform1i(locs.shoreSdfLoc, WS2_SHORE_TEX_UNIT);
        }
        if (locs.shoreOriginSizeLoc >= 0 && g_realGlUniform3f) {
            g_realGlUniform3f(locs.shoreOriginSizeLoc, g_shoreOriginX, g_shoreOriginZ, g_shoreSize);
        }
    }

    if (locs.fftDispLoc >= 0 || locs.fftGradLoc >= 0 || locs.fftFoamLoc >= 0) {
        g_fftOcean.evaluateAndUpload(ws2Time * g_curSpeedScale, g_curAmpScale, g_curSteepScale);
        if (locs.fftDispLoc >= 0 && g_realGlUniform1i) {
            g_realGlUniform1i(locs.fftDispLoc, WS2_FFT_DISP_TEX_UNIT);
        }
        if (locs.fftGradLoc >= 0 && g_realGlUniform1i) {
            g_realGlUniform1i(locs.fftGradLoc, WS2_FFT_GRAD_TEX_UNIT);
        }
        if (locs.fftFoamLoc >= 0 && g_realGlUniform1i) {
            g_realGlUniform1i(locs.fftFoamLoc, WS2_FFT_FOAM_TEX_UNIT);
        }
    }

    if (locs.boatCountLoc >= 0 && g_realGlUniform1i) {
        g_realGlUniform1i(locs.boatCountLoc, g_boatCount);
        if (g_boatCount > 0 && g_realGlUniform4fv) {
            if (locs.boatPosYawLoc    >= 0) g_realGlUniform4fv(locs.boatPosYawLoc,    g_boatCount, g_boatPosYaw);
            if (locs.boatPitchRollLoc >= 0) g_realGlUniform4fv(locs.boatPitchRollLoc, g_boatCount, g_boatPitchRoll);
        }
    }
    if (locs.bodyCountLoc >= 0 && g_realGlUniform1i) {
        g_realGlUniform1i(locs.bodyCountLoc, g_bodyCount);
        if (g_bodyCount > 0 && g_realGlUniform4fv) {
            if (locs.bodyPosYawLoc    >= 0) g_realGlUniform4fv(locs.bodyPosYawLoc,    g_bodyCount, g_bodyPosYaw);
            if (locs.bodyRotHalfXLoc  >= 0) g_realGlUniform4fv(locs.bodyRotHalfXLoc,  g_bodyCount, g_bodyRotHalfX);
            if (locs.bodyHalfYZVelLoc >= 0) g_realGlUniform4fv(locs.bodyHalfYZVelLoc, g_bodyCount, g_bodyHalfYZVel);
        }
    }
}

// Injects sampler-free visual-wave underwater detection into Hytale shaders that read IsCameraUnderwater
// (post-process underwater tint/distortion, deferred fog, caustics, and water underside!).
// Uses ZERO extra texture samplers to guarantee zero sampler-type collisions or texture-unit limit failures!
static bool patchUnderwaterMacro(std::string& src, bool allowNonFragment) {
    if (src.find("ws2IsCameraUnderWave") != std::string::npos) return false;
    const std::string macroLine = "#define IsCameraUnderwater (CameraPositionAndIsUnderwater.w)";
    size_t defPos = src.rfind(macroLine);
    if (defPos == std::string::npos) return false;
    // Only patch shaders that actually reference IsCameraUnderwater in their shader body!
    if (src.find("IsCameraUnderwater", defPos + macroLine.size()) == std::string::npos) return false;
    // Skip non-water Vertex/Geometry/Compute shaders (post-process & underwater fog are Fragment Shaders)
    if (!allowNonFragment && src.find("gl_Position") != std::string::npos) return false;

    // Insert right AFTER SceneData_inc.glsl ends so BOTH CameraPositionAndIsUnderwater AND Time are declared!
    const std::string endMark = "END: SceneData_inc.glsl";
    size_t insertPos = src.find(endMark, defPos);
    if (insertPos != std::string::npos) {
        size_t nl = src.find('\n', insertPos);
        insertPos = (nl != std::string::npos) ? (nl + 1) : src.size();
    } else {
        insertPos = defPos + macroLine.size();
    }

    const std::string inject = R"GLSL(
uniform float uWs2UwAmpScale   = 2.05;
uniform float uWs2UwSteepScale = 1.05;
uniform float uWs2UwSpeedScale = 1.08;
uniform float uWs2UwTime       = 0.0;
uniform float uWs2UwSeaLevelY  = -9999.0;
uniform float uWs2UwShoreNorm  = 0.0;

float ws2UwWaveTerm(vec2 xz, vec2 dir, float wl, float amp, float phase, float t) {
    float k = 6.2831853 / wl;
    float omega = sqrt(9.81 * k);
    return amp * cos(k * dot(dir, xz) - omega * t + phase);
}

float ws2IsCameraUnderWave() {
    if (uWs2UwSeaLevelY < -9000.0 || uWs2UwAmpScale <= 0.001) return 0.0;
    float camY = CameraPositionAndIsUnderwater.y;
    if (camY < uWs2UwSeaLevelY - 1.5 || camY > uWs2UwSeaLevelY + 6.5) return 0.0;
    float shoreNorm = uWs2UwShoreNorm;
    float shorePin = smoothstep(0.015, 0.06, shoreNorm);
    if (shorePin <= 0.001) return 0.0;

    float macroShoal = pow(smoothstep(0.03125, 1.0, shoreNorm), 1.35);
    float chopShoal  = smoothstep(0.0125, 0.34375, shoreNorm) * 0.85;
    // Use FBO-0-latched uWs2Time (100% phase-locked to server WaveField & bit-identical across K-Buffer passes!)
    float t = ((uWs2UwTime > 0.0001) ? uWs2UwTime : Time) * uWs2UwSpeedScale;
    vec2 camXZ = CameraPositionAndIsUnderwater.xz;

    float signedH = 0.0;
    float maxH = 0.0;
    float a0 = 0.56 * uWs2UwAmpScale * macroShoal; signedH += ws2UwWaveTerm(camXZ, vec2( 0.852803,  0.522233), 44.0, a0, 0.00, t); maxH += a0;
    float a1 = 0.38 * uWs2UwAmpScale * macroShoal; signedH += ws2UwWaveTerm(camXZ, vec2( 0.342020,  0.939693), 29.0, a1, 1.37, t); maxH += a1;
    float a2 = 0.25 * uWs2UwAmpScale * macroShoal; signedH += ws2UwWaveTerm(camXZ, vec2(-0.642788,  0.766044), 19.0, a2, 2.71, t); maxH += a2;
    float a3 = 0.16 * uWs2UwAmpScale * macroShoal; signedH += ws2UwWaveTerm(camXZ, vec2( 0.965926, -0.258819), 12.6, a3, 4.19, t); maxH += a3;
    float a4 = 0.10 * uWs2UwAmpScale * chopShoal;  signedH += ws2UwWaveTerm(camXZ, vec2(-0.258819, -0.965926),  6.8, a4, 0.83, t); maxH += a4;
    float a5 = 0.065 * uWs2UwAmpScale * chopShoal; signedH += ws2UwWaveTerm(camXZ, vec2( 0.615661, -0.788011),  4.5, a5, 5.42, t); maxH += a5;

    float waveH = max(0.0, signedH + maxH * 0.58) * shorePin;
    return (camY < uWs2UwSeaLevelY + waveH - 0.03) ? 1.0 : 0.0;
}
#undef IsCameraUnderwater
#define IsCameraUnderwater max(CameraPositionAndIsUnderwater.w, ws2IsCameraUnderWave())
)GLSL";

    src.insert(insertPos, inject);
    return true;
}

// Patches Hytale fullscreen Post-Process / Composite / Tonemap shaders (even those that don't reference
// IsCameraUnderwater!) to apply an immersive Sea-of-Thieves underwater tint + vignette + surface shimmer
// the exact instant the camera dips beneath a 3D visual wave crest above the base water blocks!
static bool patchPostFxUnderwaterOverlay(std::string& src) {
    if (src.find("ws2IsCameraUnderWave") != std::string::npos) return false;
    if (src.find("gl_Position") != std::string::npos) return false; // Fragment shaders only
    if (src.find("CameraPositionAndIsUnderwater") == std::string::npos) return false;
    if (src.find("fragStaticLight") != std::string::npos) return false; // Skip terrain/chunk shaders

    bool isPostFx = (src.find("uColorTexture") != std::string::npos ||
                     src.find("uBloomTexture") != std::string::npos ||
                     src.find("applyToneMapping") != std::string::npos ||
                     src.find("ToneMap") != std::string::npos ||
                     src.find("OITComposite") != std::string::npos ||
                     src.find("uDistortionTexture") != std::string::npos);
    if (!isPostFx) return false;

    // Insert right BEFORE void main() so our helper is NEVER trapped inside an inactive #if block (fixes shader #175!)
    size_t insertPos = src.find("void main()");
    if (insertPos == std::string::npos) return false;

    // Detect the ACTUAL active output variable by searching backwards inside main() (fixes shader #115!)
    size_t lastBrace = src.rfind('}');
    if (lastBrace == std::string::npos || lastBrace <= insertPos) return false;
    std::string mainBody = src.substr(insertPos, lastBrace - insertPos);
    std::string outVar;
    size_t bestPos = std::string::npos;
    auto checkOut = [&](const char* name) {
        std::string p1 = std::string(name) + " =";
        std::string p2 = std::string(name) + ".rgb";
        size_t pos1 = mainBody.rfind(p1);
        size_t pos2 = mainBody.rfind(p2);
        size_t p = (pos1 == std::string::npos) ? pos2 : ((pos2 == std::string::npos) ? pos1 : (pos1 > pos2 ? pos1 : pos2));
        if (p != std::string::npos && (bestPos == std::string::npos || p > bestPos)) {
            bestPos = p;
            outVar = name;
        }
    };
    checkOut("outColor0");
    checkOut("outColor");
    checkOut("fragColor");
    if (outVar.empty()) return false;

    const std::string helper = R"GLSL(
uniform float uWs2UwAmpScale   = 2.05;
uniform float uWs2UwSteepScale = 1.05;
uniform float uWs2UwSpeedScale = 1.08;
uniform float uWs2UwTime       = 0.0;
uniform float uWs2UwSeaLevelY  = -9999.0;
uniform float uWs2UwShoreNorm  = 0.0;

float ws2UwWaveTerm(vec2 xz, vec2 dir, float wl, float amp, float phase, float t) {
    float k = 6.2831853 / wl;
    float omega = sqrt(9.81 * k);
    return amp * cos(k * dot(dir, xz) - omega * t + phase);
}

float ws2IsCameraUnderWave() {
    if (uWs2UwSeaLevelY < -9000.0 || uWs2UwAmpScale <= 0.001) return 0.0;
    float camY = CameraPositionAndIsUnderwater.y;
    if (camY < uWs2UwSeaLevelY - 1.5 || camY > uWs2UwSeaLevelY + 6.5) return 0.0;
    float shoreNorm = uWs2UwShoreNorm;
    float shorePin = smoothstep(0.015, 0.06, shoreNorm);
    if (shorePin <= 0.001) return 0.0;

    float macroShoal = pow(smoothstep(0.03125, 1.0, shoreNorm), 1.35);
    float chopShoal  = smoothstep(0.0125, 0.34375, shoreNorm) * 0.85;
    float t = uWs2UwTime * uWs2UwSpeedScale;
    vec2 camXZ = CameraPositionAndIsUnderwater.xz;

    float signedH = 0.0;
    float maxH = 0.0;
    float a0 = 0.56 * uWs2UwAmpScale * macroShoal; signedH += ws2UwWaveTerm(camXZ, vec2( 0.852803,  0.522233), 44.0, a0, 0.00, t); maxH += a0;
    float a1 = 0.38 * uWs2UwAmpScale * macroShoal; signedH += ws2UwWaveTerm(camXZ, vec2( 0.342020,  0.939693), 29.0, a1, 1.37, t); maxH += a1;
    float a2 = 0.25 * uWs2UwAmpScale * macroShoal; signedH += ws2UwWaveTerm(camXZ, vec2(-0.642788,  0.766044), 19.0, a2, 2.71, t); maxH += a2;
    float a3 = 0.16 * uWs2UwAmpScale * macroShoal; signedH += ws2UwWaveTerm(camXZ, vec2( 0.965926, -0.258819), 12.6, a3, 4.19, t); maxH += a3;
    float a4 = 0.10 * uWs2UwAmpScale * chopShoal;  signedH += ws2UwWaveTerm(camXZ, vec2(-0.258819, -0.965926),  6.8, a4, 0.83, t); maxH += a4;
    float a5 = 0.065 * uWs2UwAmpScale * chopShoal; signedH += ws2UwWaveTerm(camXZ, vec2( 0.615661, -0.788011),  4.5, a5, 5.42, t); maxH += a5;

    float waveH = max(0.0, signedH + maxH * 0.58) * shorePin;
    return (camY < uWs2UwSeaLevelY + waveH + 0.05) ? 1.0 : 0.0;
}
)GLSL";

    src.insert(insertPos, helper);

    lastBrace = src.rfind('}');
    if (lastBrace == std::string::npos) return false;
    std::string uwOverlay =
        "\n    if (CameraPositionAndIsUnderwater.w < 0.5 && ws2IsCameraUnderWave() > 0.5) {\n"
        "        vec2 uvN = gl_FragCoord.xy * ViewportInfo.zw;\n"
        "        float vig = smoothstep(0.10, 0.95, length(uvN - vec2(0.5)) * 1.45);\n"
        "        float shimmer = 0.06 * sin(uvN.x * 18.0 + uWs2UwTime * 3.1) * cos(uvN.y * 14.0 - uWs2UwTime * 2.4);\n"
        "        vec3 uwTint = mix(vec3(0.04, 0.36, 0.44), vec3(0.01, 0.14, 0.22), vig);\n"
        "        " + outVar + ".rgb = mix(" + outVar + ".rgb * vec3(0.58, 0.94, 1.02), uwTint, clamp(0.46 + 0.26 * vig + shimmer, 0.30, 0.82));\n"
        "    }\n";
    src.insert(lastBrace, uwOverlay);
    return true;
}

// Extracts the exact SceneData_inc.glsl section from MapChunkVS so TES shares bit-exact UBO layout!
static std::string extractSceneDataBlock(const std::string& vsSrc) {
    const std::string beginMark = "BEGIN: SceneData_inc.glsl";
    const std::string endMark = "END: SceneData_inc.glsl";
    size_t b = vsSrc.find(beginMark);
    if (b == std::string::npos) return {};
    b = vsSrc.find('\n', b);
    size_t e = vsSrc.find(endMark, b);
    if (b == std::string::npos || e == std::string::npos || e <= b) return {};
    size_t lineStart = vsSrc.rfind('\n', e);
    if (lineStart == std::string::npos || lineStart < b) lineStart = e;
    return vsSrc.substr(b + 1, lineStart - (b + 1));
}

// Patches ONLY static ALPHA_BLEND MapChunkVS (where water renders) to hand off undisplaced geometry to TCS/TES.
static bool patchWaterVertexShader(std::string& src, std::string& outSceneDataBlock) {
    if (src.find("#define ALPHA_BLEND 1") == std::string::npos ||
        src.find("#define ANIMATED 0") == std::string::npos ||
        src.find("#define USE_SCENE_DATA_OVERRIDE 1") != std::string::npos ||
        src.find("FluidOffsetAmplitude") == std::string::npos ||
        src.find("EFFECT_WATER") == std::string::npos ||
        src.find("positionWS.y += fluidOffset") == std::string::npos) {
        return false;
    }

    outSceneDataBlock = extractSceneDataBlock(src);
    if (outSceneDataBlock.empty()) {
        ws2Log("WARN: Could not extract SceneData_inc block from MapChunkVS");
        return false;
    }

    // 1. Add lightweight VS -> TCS handoff varyings right before void main()
    size_t mainPos = src.find("void main()");
    if (mainPos == std::string::npos) return false;
    src.insert(mainPos, "\nflat out int vWs2PatchKind;\nout vec3 vWs2BasePosWS;\nout float vWs2EffectParam;\n\n");

    // 2. Initialize defaults at start of main()
    size_t mainBrace = src.find('{', src.find("void main()"));
    if (mainBrace == std::string::npos) return false;
    src.insert(mainBrace + 1, "\n    vWs2PatchKind = 0; vWs2BasePosWS = vec3(0.0); vWs2EffectParam = 1.0;\n");

    // 3. Remove 16-block USE_OIT cap and 64-block cap so water always enters the wave block
    const std::string oitCap = "maxDistanceForWaves = IsCameraUnderwater > 0 ? 8.0 : 16.0;";
    size_t oitPos = src.find(oitCap);
    if (oitPos != std::string::npos) {
        src.replace(oitPos, oitCap.size(), "maxDistanceForWaves = 220.0;");
    }
    const std::string stdCap = "float maxDistanceForWaves = 64.0;";
    size_t stdPos = src.find(stdCap);
    if (stdPos != std::string::npos) {
        src.replace(stdPos, stdCap.size(), "float maxDistanceForWaves = 220.0;");
    }

    // 4. For water, tag vWs2PatchKind & leave positionWS UNDISPLACED so TCS measures exact block edge lengths!
    size_t anchor = src.find("positionWS.y += fluidOffset");
    if (anchor == std::string::npos) return false;
    size_t lineEnd = src.find(';', anchor);
    if (lineEnd == std::string::npos) return false;

    std::string replacement = R"GLSL(
                if (effectID == EFFECT_WATER || effectID == EFFECT_WATERENVIRONMENTCOLOR || effectID == EFFECT_WATERENVIRONMENTTRANSITION) {
                    if ((IsCameraUnderwater < 0.5 && normal.y < -0.5) || (IsCameraUnderwater > 0.5 && normal.y > 0.5)) {
                        vWs2PatchKind = -1; // Hardware-culled in TCS
                    } else if (abs(normal.y) > 0.5) {
                        vWs2PatchKind = 1;  // Top water face -> integer-edge tessellated in TCS + Gerstner displaced in TES!
                        vWs2EffectParam = float(effectParam);
                    } else if (effectParam > 0) {
                        vWs2PatchKind = 2;  // Side water face top vertex -> follows wave cleanly
                        vWs2EffectParam = 0.0;
                    }
                } else {
                    positionWS.y += fluidOffset * waveFadeOut;
                }
)GLSL";
    src.replace(anchor, (lineEnd - anchor) + 1, replacement);

    // 5. Capture final undisplaced positionWS right before fragPositionWS assignment
    const std::string fragPosAnchor = "fragPositionWS = positionWS.xyz;";
    size_t fpPos = src.find(fragPosAnchor);
    if (fpPos == std::string::npos) return false;
    src.insert(fpPos, "vWs2BasePosWS = positionWS.xyz;\n    ");
    return true;
}

static bool patchWaterFragmentShader(std::string& src) {
    if (src.find("#define ALPHA_BLEND 1") == std::string::npos ||
        src.find("#define ANIMATED 0") == std::string::npos ||
        src.find("#define USE_SCENE_DATA_OVERRIDE 1") != std::string::npos ||
        src.find("uWaterQuality") == std::string::npos ||
        src.find("shoreLineFactor") == std::string::npos ||
        src.find("shoreLineColor") == std::string::npos) {
        return false;
    }

    std::string fsMod = readTextFile(g_baseDir + "\\ws2_shaders\\ws2_ocean_fs.glsl");
    if (fsMod.empty()) {
        ws2Log("ERROR: Missing ws2_shaders\\ws2_ocean_fs.glsl");
        return false;
    }

    size_t mainPos = src.find("void main()");
    if (mainPos == std::string::npos) return false;
    src.insert(mainPos, "\n" + fsMod + "\n");

    // 1. Hook bentNormal right BEFORE Hytale's SSR raycast so real reflections ripple across our 3D swells!
    const std::string bentAnchor = "bentNormal *= sign(normalWS.y);";
    size_t bentPos = src.find(bentAnchor);
    if (bentPos != std::string::npos) {
        src.insert(bentPos + bentAnchor.size(),
            "\n        bentNormal = ws2BendNormalForSSR(bentNormal, fragPositionWS, isHorizontalFaceValue);\n"
        );
    }

    // 2. Hook final water color + Alex Tardif depth-softened shoreline alpha!
    const std::string anchorStr = "outColor0.rgb = mix(outColor0.rgb, shoreLineColor.rgb, shoreLineFactor);";
    size_t anchor = src.find(anchorStr);
    if (anchor == std::string::npos) return false;

    std::string injectCall =
        "\n        outColor0.rgb = ws2ApplySeaOfThievesWater(outColor0.rgb, finalSurfaceWaterColor.rgb, finalUnderWaterColor.rgb, fragPositionWS, bentNormal, deltaZ, fragStaticLight.a, uLowResDepthTexture, screenUV, fragPositionVS.z);\n"
        "        outColor0.a = ws2ComputeShoreAlpha(deltaZ, vWs2WorldXZ, Time);\n";
    src.insert(anchor + anchorStr.size(), injectCall);

    // Hardware backface discard ONLY for waves BELOW eye level (fragPositionWS.y <= 0.0)!
    // Keeps 2x K-Buffer overdraw reduction on ocean troughs while NEVER culling the wave ceiling above your head!
    const std::string kbufPass1Anchor = "if (uOITMethod == OIT_KBUFFER_KEYS)";
    size_t frontPos = src.rfind(kbufPass1Anchor);
    if (frontPos != std::string::npos) {
        src.insert(frontPos,
            "    if (IsCameraUnderwater < 0.5 && isWater(effectID) && fragNormalWS.y > 0.5 && !gl_FrontFacing && fragPositionWS.y <= 0.0) discard;\n"
        );
    }

    return true;
}

static std::string buildTessControlShaderSource() {
    return R"GLSL(#version 410 core
layout(vertices = 3) out;

flat in int  fragPackedData[];
flat in vec3 fragNormalWS[];
flat in vec2 fragAtlasPages[];
in vec3  fragTintColor[];
in vec2  fragTexCoords[];
in vec4  fragStaticLight[];
in vec3  fragPositionWS[];
in vec3  fragPositionVS[];
in vec4  fragFog[];
in float fragTexOffsetY[];
in vec2  fragLargeTexCoords[];
flat in int vWs2PatchKind[];
in vec3  vWs2BasePosWS[];
in float vWs2EffectParam[];

flat out int  tcsPackedData[];
flat out vec3 tcsNormalWS[];
flat out vec2 tcsAtlasPages[];
out vec3  tcsTintColor[];
out vec2  tcsTexCoords[];
out vec4  tcsStaticLight[];
out vec3  tcsPositionWS[];
out vec3  tcsPositionVS[];
out vec4  tcsFog[];
out float tcsTexOffsetY[];
out vec2  tcsLargeTexCoords[];
flat out int tcsPatchKind[];
out vec3  tcsBasePosWS[];
out float tcsEffectParam[];

void main() {
    gl_out[gl_InvocationID].gl_Position = gl_in[gl_InvocationID].gl_Position;
    tcsPackedData[gl_InvocationID]      = fragPackedData[gl_InvocationID];
    tcsNormalWS[gl_InvocationID]        = fragNormalWS[gl_InvocationID];
    tcsAtlasPages[gl_InvocationID]      = fragAtlasPages[gl_InvocationID];
    tcsTintColor[gl_InvocationID]       = fragTintColor[gl_InvocationID];
    tcsTexCoords[gl_InvocationID]       = fragTexCoords[gl_InvocationID];
    tcsStaticLight[gl_InvocationID]     = fragStaticLight[gl_InvocationID];
    tcsPositionWS[gl_InvocationID]      = fragPositionWS[gl_InvocationID];
    tcsPositionVS[gl_InvocationID]      = fragPositionVS[gl_InvocationID];
    tcsFog[gl_InvocationID]             = fragFog[gl_InvocationID];
    tcsTexOffsetY[gl_InvocationID]      = fragTexOffsetY[gl_InvocationID];
    tcsLargeTexCoords[gl_InvocationID]  = fragLargeTexCoords[gl_InvocationID];
    tcsPatchKind[gl_InvocationID]       = vWs2PatchKind[gl_InvocationID];
    tcsBasePosWS[gl_InvocationID]       = vWs2BasePosWS[gl_InvocationID];
    tcsEffectParam[gl_InvocationID]     = vWs2EffectParam[gl_InvocationID];

    if (gl_InvocationID == 0) {
        int k0 = vWs2PatchKind[0];
        int k1 = vWs2PatchKind[1];
        int k2 = vWs2PatchKind[2];
        if (k0 == -1 || k1 == -1 || k2 == -1) {
            // Hardware-cull underside back-facing water faces (zero OIT checkerboard!)
            gl_TessLevelOuter[0] = 0.0;
            gl_TessLevelOuter[1] = 0.0;
            gl_TessLevelOuter[2] = 0.0;
            gl_TessLevelInner[0] = 0.0;
        } else if (k0 == 1 || k1 == 1 || k2 == 1) {
            // Exact 0.5m sub-block tessellation (2x integer-edge factor):
            // Max chunk edge is 32 blocks -> 32 * 2 = 64.0 (NEVER hits OpenGL 64.0 clamp!),
            // guaranteeing 0.000000 cm T-junction seam gap on every edge up to 32m!
            float e0 = length(vWs2BasePosWS[1].xz - vWs2BasePosWS[2].xz); // opposite v0
            float e1 = length(vWs2BasePosWS[2].xz - vWs2BasePosWS[0].xz); // opposite v1
            float e2 = length(vWs2BasePosWS[0].xz - vWs2BasePosWS[1].xz); // opposite v2

            float l0 = clamp(round(e0) * 2.0, 2.0, 64.0);
            float l1 = clamp(round(e1) * 2.0, 2.0, 64.0);
            float l2 = clamp(round(e2) * 2.0, 2.0, 64.0);

            gl_TessLevelOuter[0] = l0;
            gl_TessLevelOuter[1] = l1;
            gl_TessLevelOuter[2] = l2;
            gl_TessLevelInner[0] = max(l0, max(l1, l2));
        } else {
            // Non-water alpha-blended geometry (glass, ice, lava, side faces): 1x pass-through
            gl_TessLevelOuter[0] = 1.0;
            gl_TessLevelOuter[1] = 1.0;
            gl_TessLevelOuter[2] = 1.0;
            gl_TessLevelInner[0] = 1.0;
        }
    }
}
)GLSL";
}

static std::string buildTessEvalShaderSource(const std::string& sceneDataBlock, const std::string& waveModule) {
    std::ostringstream ss;
    ss << "#version 410 core\n";
    ss << "layout(triangles, equal_spacing, ccw) in;\n\n";
    ss << sceneDataBlock << "\n\n";
    ss << waveModule << "\n\n";
    ss << R"GLSL(
flat in int  tcsPackedData[];
flat in vec3 tcsNormalWS[];
flat in vec2 tcsAtlasPages[];
in vec3  tcsTintColor[];
in vec2  tcsTexCoords[];
in vec4  tcsStaticLight[];
in vec3  tcsPositionWS[];
in vec3  tcsPositionVS[];
in vec4  tcsFog[];
in float tcsTexOffsetY[];
in vec2  tcsLargeTexCoords[];
flat in int tcsPatchKind[];
in vec3  tcsBasePosWS[];
in float tcsEffectParam[];

flat out int  fragPackedData;
flat out vec3 fragNormalWS;
flat out vec2 fragAtlasPages;
out vec3  fragTintColor;
out vec2  fragTexCoords;
out vec4  fragStaticLight;
out vec3  fragPositionWS;
out vec3  fragPositionVS;
out vec4  fragFog;
out float fragTexOffsetY;
out vec2  fragLargeTexCoords;

out float vWs2WaveHeight;
out float vWs2WaveFoam;
out float vWs2WaveMask;
out float vWs2ShoreNorm;
out vec2  vWs2WorldXZ;

void main() {
    vec3 bc = gl_TessCoord;

    fragPackedData     = tcsPackedData[0];
    fragNormalWS       = tcsNormalWS[0];
    fragAtlasPages     = tcsAtlasPages[0];
    fragTintColor      = bc.x * tcsTintColor[0]      + bc.y * tcsTintColor[1]      + bc.z * tcsTintColor[2];
    fragTexCoords      = bc.x * tcsTexCoords[0]      + bc.y * tcsTexCoords[1]      + bc.z * tcsTexCoords[2];
    fragStaticLight    = bc.x * tcsStaticLight[0]    + bc.y * tcsStaticLight[1]    + bc.z * tcsStaticLight[2];
    fragFog            = bc.x * tcsFog[0]            + bc.y * tcsFog[1]            + bc.z * tcsFog[2];
    fragTexOffsetY     = bc.x * tcsTexOffsetY[0]     + bc.y * tcsTexOffsetY[1]     + bc.z * tcsTexOffsetY[2];
    fragLargeTexCoords = bc.x * tcsLargeTexCoords[0] + bc.y * tcsLargeTexCoords[1] + bc.z * tcsLargeTexCoords[2];

    vec3 posWS = bc.x * tcsBasePosWS[0] + bc.y * tcsBasePosWS[1] + bc.z * tcsBasePosWS[2];
    float effParam = bc.x * tcsEffectParam[0] + bc.y * tcsEffectParam[1] + bc.z * tcsEffectParam[2];
    int maxKind = max(tcsPatchKind[0], max(tcsPatchKind[1], tcsPatchKind[2]));

    if (maxKind == 1 || maxKind == 2) {
        float dist = length(posWS);
        float ws2Fade = 1.0 - smoothstep(WS2_MAX_WAVE_DIST * 0.55, WS2_MAX_WAVE_DIST, dist);
        vec2 worldXZ = posWS.xz + CameraPosition.xz;

        // #1 64-block multi-band coastal shoaling + #2 strict effectParam shore-pinning:
        // Forces water touching any non-water block (effParam==0 or shoreNorm<=0.02) to stay pinned
        // at exact vanilla block height (0.0m), while macro swells gradually build over 0..64 blocks!
        float shoreNorm = ws2SampleShoreNorm(worldXZ);
        float shorePin = clamp(effParam, 0.0, 1.0) * smoothstep(0.0075, 0.03, shoreNorm);

        Ws2Gerstner w = ws2EvaluateOceanTES(worldXZ, Time, dist, shoreNorm);

        float sideWeight = (maxKind == 1) ? 1.0 : (
            (tcsPatchKind[0] == 2 ? bc.x : 0.0) +
            (tcsPatchKind[1] == 2 ? bc.y : 0.0) +
            (tcsPatchKind[2] == 2 ? bc.z : 0.0)
        );
        float maskY = sideWeight * ws2Fade * shorePin;
        float maskXZ = (maxKind == 1 ? 1.0 : 0.0) * ws2Fade * shorePin;

        posWS.x += w.disp.x * maskXZ;
        posWS.z += w.disp.z * maskXZ;
        posWS.y += w.disp.y * maskY;

        vWs2WaveHeight = w.rawWave * maskY;
        vWs2WaveFoam   = w.foam * maskY;
        vWs2WaveMask   = maskY;
        vWs2ShoreNorm  = shoreNorm;
        vWs2WorldXZ    = worldXZ;

        fragPositionWS = posWS;
        fragPositionVS = mat3(ViewMatrix) * posWS;
        gl_Position = ViewProjectionMatrix * vec4(posWS + normalize(posWS) * 0.01, 1.0);
    } else {
        vWs2WaveHeight = 0.0;
        vWs2WaveFoam   = 0.0;
        vWs2WaveMask   = 0.0;
        vWs2ShoreNorm  = 1.0;
        vWs2WorldXZ    = posWS.xz + CameraPosition.xz;

        fragPositionWS = bc.x * tcsPositionWS[0] + bc.y * tcsPositionWS[1] + bc.z * tcsPositionWS[2];
        fragPositionVS = bc.x * tcsPositionVS[0] + bc.y * tcsPositionVS[1] + bc.z * tcsPositionVS[2];
        gl_Position = bc.x * gl_in[0].gl_Position + bc.y * gl_in[1].gl_Position + bc.z * gl_in[2].gl_Position;
    }
}
)GLSL";
    return ss.str();
}

static GLuint compileInternalShader(GLenum type, const std::string& src, const std::string& label) {
    ensureGLFuncs();
    if (!g_realGlCreateShader || !g_realGlShaderSource || !g_realGlCompileShader) return 0;
    GLuint s = g_realGlCreateShader(type);
    const GLchar* ptr = src.c_str();
    GLint len = static_cast<GLint>(src.size());
    g_realGlShaderSource(s, 1, &ptr, &len);
    g_realGlCompileShader(s);

    GLint status = 0;
    g_realGlGetShaderiv(s, GL_COMPILE_STATUS, &status);
    if (status == 0) {
        GLint logLen = 0;
        g_realGlGetShaderiv(s, GL_INFO_LOG_LENGTH, &logLen);
        std::string info(static_cast<size_t>(logLen > 0 ? logLen : 1), '\0');
        if (logLen > 0) g_realGlGetShaderInfoLog(s, logLen, nullptr, info.data());
        ws2Log("COMPILE FAILED for " + label + ":\n" + info);
        g_realGlDeleteShader(s);
        return 0;
    }
    ws2Log("COMPILE SUCCEEDED for " + label + "!");
    return s;
}

static void APIENTRY ws2_glShaderSource(GLuint shader, GLsizei count, const GLchar* const* string, const GLint* length) {
    if (!g_realGlShaderSource) return;
    if (count <= 0 || !string) {
        g_realGlShaderSource(shader, count, string, length);
        return;
    }

    std::string fullSrc;
    for (GLsizei i = 0; i < count; ++i) {
        if (!string[i]) continue;
        if (length && length[i] >= 0) fullSrc.append(string[i], static_cast<size_t>(length[i]));
        else fullSrc.append(string[i]);
    }

    std::string patched = fullSrc;
    std::string sceneBlock;
    PatchedShaderInfo info;
    bool didPatch = false;

    if (patchWaterVertexShader(patched, sceneBlock)) {
        didPatch = true;
        info.origSource = fullSrc;
        info.label = "MapChunkVS (TessWater)";
        info.isTessWaterVS = true;
        info.sceneDataBlock = sceneBlock;
        if (isWs2DebugEnabled()) {
            writeTextFile(g_baseDir + "\\ws2_shaders\\last_patched_vs.glsl", patched);
        }
    } else if (patchWaterFragmentShader(patched)) {
        didPatch = true;
        info.origSource = fullSrc;
        info.label = "MapChunkFS (Water)";
        info.isWaterFS = true;
        if (isWs2DebugEnabled()) {
            writeTextFile(g_baseDir + "\\ws2_shaders\\last_patched_fs.glsl", patched);
        }
    } else if (patchPostFxUnderwaterOverlay(patched)) {
        didPatch = true;
        info.origSource = fullSrc;
        info.label = "PostFX (UnderwaterOverlay)";
        info.isUnderwaterPatched = true;
    } else if (patchUnderwaterMacro(patched, false)) {
        didPatch = true;
        info.origSource = fullSrc;
        info.label = "UnderwaterHook";
        info.isUnderwaterPatched = true;
    }

    if (didPatch) {
        {
            std::lock_guard<std::mutex> lock(g_mutex);
            g_patchedShaders[shader] = info;
        }
        ws2Log("Patched shader #" + std::to_string(shader) + " -> " + info.label);
        const GLchar* ptr = patched.c_str();
        GLint len = static_cast<GLint>(patched.size());
        g_realGlShaderSource(shader, 1, &ptr, &len);
        return;
    }

    g_realGlShaderSource(shader, count, string, length);
}

static void APIENTRY ws2_glCompileShader(GLuint shader) {
    if (!g_realGlCompileShader) return;
    g_realGlCompileShader(shader);

    PatchedShaderInfo info;
    bool found = false;
    {
        std::lock_guard<std::mutex> lock(g_mutex);
        auto it = g_patchedShaders.find(shader);
        if (it != g_patchedShaders.end()) {
            info = it->second;
            found = true;
        }
    }
    if (!found) return;

    ensureGLFuncs();
    if (g_realGlGetShaderiv && g_realGlGetShaderInfoLog) {
        GLint status = 0;
        g_realGlGetShaderiv(shader, GL_COMPILE_STATUS, &status);
        if (status == 0) {
            GLint logLen = 0;
            g_realGlGetShaderiv(shader, GL_INFO_LOG_LENGTH, &logLen);
            std::string logStr(static_cast<size_t>(logLen > 0 ? logLen : 1), '\0');
            if (logLen > 0) g_realGlGetShaderInfoLog(shader, logLen, nullptr, logStr.data());
            ws2Log("COMPILE FAILED for " + info.label + " (falling back to vanilla):\n" + logStr);
            const GLchar* ptr = info.origSource.c_str();
            GLint len = static_cast<GLint>(info.origSource.size());
            g_realGlShaderSource(shader, 1, &ptr, &len);
            g_realGlCompileShader(shader);
            std::lock_guard<std::mutex> lock(g_mutex);
            g_patchedShaders.erase(shader);
        } else {
            ws2Log("COMPILE SUCCEEDED for " + info.label + "!");
        }
    }
}

static void APIENTRY ws2_glAttachShader(GLuint program, GLuint shader) {
    if (g_realGlAttachShader) g_realGlAttachShader(program, shader);
    std::lock_guard<std::mutex> lock(g_mutex);
    g_programShaders[program].push_back(shader);
}

static Ws2UniformLocs queryWs2Uniforms(GLuint program) {
    Ws2UniformLocs locs;
    if (g_realGlGetUniformLocation) {
        locs.ampLoc             = g_realGlGetUniformLocation(program, "uWs2AmpScale");
        locs.steepLoc           = g_realGlGetUniformLocation(program, "uWs2SteepScale");
        locs.speedLoc           = g_realGlGetUniformLocation(program, "uWs2SpeedScale");
        locs.timeLoc            = g_realGlGetUniformLocation(program, "uWs2Time");
        locs.seaLevelLoc        = g_realGlGetUniformLocation(program, "uWs2SeaLevelY");
        locs.uwAmpLoc           = g_realGlGetUniformLocation(program, "uWs2UwAmpScale");
        locs.uwSteepLoc         = g_realGlGetUniformLocation(program, "uWs2UwSteepScale");
        locs.uwSpeedLoc         = g_realGlGetUniformLocation(program, "uWs2UwSpeedScale");
        locs.uwTimeLoc          = g_realGlGetUniformLocation(program, "uWs2UwTime");
        locs.uwSeaLevelLoc      = g_realGlGetUniformLocation(program, "uWs2UwSeaLevelY");
        locs.uwShoreNormLoc     = g_realGlGetUniformLocation(program, "uWs2UwShoreNorm");
        locs.shoreSdfLoc        = g_realGlGetUniformLocation(program, "uWs2ShoreSdf");
        locs.shoreOriginSizeLoc = g_realGlGetUniformLocation(program, "uWs2ShoreOriginSize");
        locs.fftDispLoc         = g_realGlGetUniformLocation(program, "uWs2FftDisp");
        locs.fftGradLoc         = g_realGlGetUniformLocation(program, "uWs2FftGrad");
        locs.fftFoamLoc         = g_realGlGetUniformLocation(program, "uWs2FftFoam");
        locs.boatCountLoc       = g_realGlGetUniformLocation(program, "uWs2BoatCount");
        locs.boatPosYawLoc      = g_realGlGetUniformLocation(program, "uWs2BoatPosYaw");
        locs.boatPitchRollLoc   = g_realGlGetUniformLocation(program, "uWs2BoatPitchRoll");
        locs.bodyCountLoc       = g_realGlGetUniformLocation(program, "uWs2BodyCount");
        locs.bodyPosYawLoc      = g_realGlGetUniformLocation(program, "uWs2BodyPosYaw");
        locs.bodyRotHalfXLoc    = g_realGlGetUniformLocation(program, "uWs2BodyRotHalfX");
        locs.bodyHalfYZVelLoc   = g_realGlGetUniformLocation(program, "uWs2BodyHalfYZVel");
        locs.oitParamsLoc       = g_realGlGetUniformLocation(program, "uOITParams");
    }
    return locs;
}

static void APIENTRY ws2_glLinkProgram(GLuint program) {
    if (!g_realGlLinkProgram) return;

    std::string sceneBlock;
    bool hasTessVS = false;
    bool hasWaterFS = false;
    bool hasUnderwaterHook = false;
    {
        std::lock_guard<std::mutex> lock(g_mutex);
        auto it = g_programShaders.find(program);
        if (it != g_programShaders.end()) {
            for (GLuint s : it->second) {
                auto sit = g_patchedShaders.find(s);
                if (sit != g_patchedShaders.end()) {
                    if (sit->second.isTessWaterVS) {
                        hasTessVS = true;
                        sceneBlock = sit->second.sceneDataBlock;
                    }
                    if (sit->second.isWaterFS) {
                        hasWaterFS = true;
                    }
                    if (sit->second.isUnderwaterPatched) {
                        hasUnderwaterHook = true;
                    }
                }
            }
        }
    }

    bool alreadyHasTess = false;
    {
        std::lock_guard<std::mutex> lock(g_mutex);
        alreadyHasTess = (g_tessPrograms.find(program) != g_tessPrograms.end());
    }

    if (alreadyHasTess) {
        // Program already has our TCS + TES attached; just relink cleanly and refresh uniform locations!
        g_realGlLinkProgram(program);
        ensureGLFuncs();
        GLint linked = 0;
        if (g_realGlGetProgramiv) g_realGlGetProgramiv(program, GL_LINK_STATUS, &linked);
        if (linked) {
            Ws2UniformLocs locs = queryWs2Uniforms(program);
            std::lock_guard<std::mutex> lock(g_mutex);
            g_ws2UniformPrograms[program] = locs;
        }
        return;
    }

    if (hasTessVS && hasWaterFS) {
        std::string waveMod = readTextFile(g_baseDir + "\\ws2_shaders\\ws2_ocean_vs.glsl");
        std::string tcsSrc = buildTessControlShaderSource();
        std::string tesSrc = buildTessEvalShaderSource(sceneBlock, waveMod);
        writeTextFile(g_baseDir + "\\ws2_shaders\\last_generated_tcs.glsl", tcsSrc);
        writeTextFile(g_baseDir + "\\ws2_shaders\\last_generated_tes.glsl", tesSrc);

        GLuint tcs = compileInternalShader(GL_TESS_CONTROL_SHADER, tcsSrc, "MapChunkTCS (Water)");
        GLuint tes = compileInternalShader(GL_TESS_EVALUATION_SHADER, tesSrc, "MapChunkTES (Water)");
        if (tcs && tes) {
            g_realGlAttachShader(program, tcs);
            g_realGlAttachShader(program, tes);
            g_realGlLinkProgram(program);

            GLint linked = 0;
            g_realGlGetProgramiv(program, GL_LINK_STATUS, &linked);
            if (linked) {
                ensureGLFuncs();
                Ws2UniformLocs locs = queryWs2Uniforms(program);
                ws2Log("LINK SUCCEEDED for Tessellated Water Program #" + std::to_string(program) +
                    " (amp=" + std::to_string(locs.ampLoc) +
                    " time=" + std::to_string(locs.timeLoc) +
                    " seaY=" + std::to_string(locs.seaLevelLoc) +
                    " sdf=" + std::to_string(locs.shoreSdfLoc) +
                    " oitParams=" + std::to_string(locs.oitParamsLoc) + ")!");
                {
                    std::lock_guard<std::mutex> lock(g_mutex);
                    g_tessPrograms.insert(program);
                    g_ws2UniformPrograms[program] = locs;
                    g_capturedSceneDataBlock = sceneBlock;
                    g_lastWaterProgram = program;
                }
                g_realGlDeleteShader(tcs);
                g_realGlDeleteShader(tes);
                return;
            } else {
                GLint logLen = 0;
                g_realGlGetProgramiv(program, GL_INFO_LOG_LENGTH, &logLen);
                std::string logStr(static_cast<size_t>(logLen > 0 ? logLen : 1), '\0');
                if (logLen > 0) g_realGlGetProgramInfoLog(program, logLen, nullptr, logStr.data());
                ws2Log("LINK FAILED for Tessellated Water Program #" + std::to_string(program) + ":\n" + logStr);
                g_realGlDetachShader(program, tcs);
                g_realGlDetachShader(program, tes);
                g_realGlDeleteShader(tcs);
                g_realGlDeleteShader(tes);
            }
        } else {
            if (tcs) g_realGlDeleteShader(tcs);
            if (tes) g_realGlDeleteShader(tes);
        }
    }

    g_realGlLinkProgram(program);

    // Register non-water programs that got the visual-wave underwater hook (post-process, deferred fog, caustics)!
    if (hasUnderwaterHook) {
        ensureGLFuncs();
        GLint linked = 0;
        if (g_realGlGetProgramiv) g_realGlGetProgramiv(program, GL_LINK_STATUS, &linked);
        if (linked) {
            Ws2UniformLocs locs = queryWs2Uniforms(program);
            if (locs.hasAny()) {
                {
                    std::lock_guard<std::mutex> lock(g_mutex);
                    g_ws2UniformPrograms[program] = locs;
                }
                ws2Log("LINK SUCCEEDED for Underwater-Hooked Program #" + std::to_string(program) +
                    " (time=" + std::to_string(locs.uwTimeLoc) + " seaY=" + std::to_string(locs.uwSeaLevelLoc) + ")");
            }
        } else {
            // Automatic vanilla fallback if any non-water program ever fails to link!
            GLint logLen = 0;
            if (g_realGlGetProgramiv) g_realGlGetProgramiv(program, GL_INFO_LOG_LENGTH, &logLen);
            std::string logStr(static_cast<size_t>(logLen > 0 ? logLen : 1), '\0');
            if (logLen > 0 && g_realGlGetProgramInfoLog) g_realGlGetProgramInfoLog(program, logLen, nullptr, logStr.data());
            ws2Log("LINK FAILED for Underwater-Hooked Program #" + std::to_string(program) + " (reverting to vanilla):\n" + logStr);
            std::vector<GLuint> attached;
            {
                std::lock_guard<std::mutex> lock(g_mutex);
                auto it = g_programShaders.find(program);
                if (it != g_programShaders.end()) attached = it->second;
            }
            for (GLuint s : attached) {
                std::string orig;
                {
                    std::lock_guard<std::mutex> lock(g_mutex);
                    auto sit = g_patchedShaders.find(s);
                    if (sit != g_patchedShaders.end() && sit->second.isUnderwaterPatched && !sit->second.isTessWaterVS && !sit->second.isWaterFS) {
                        orig = sit->second.origSource;
                        g_patchedShaders.erase(sit);
                    }
                }
                if (!orig.empty() && g_realGlShaderSource && g_realGlCompileShader) {
                    const GLchar* ptr = orig.c_str();
                    GLint len = static_cast<GLint>(orig.size());
                    g_realGlShaderSource(s, 1, &ptr, &len);
                    g_realGlCompileShader(s);
                }
            }
            g_realGlLinkProgram(program);
        }
    }
}

static bool isCurrentProgramTessellated() {
    if (g_currentProgram == 0) return false;
    std::lock_guard<std::mutex> lock(g_mutex);
    return g_tessPrograms.find(g_currentProgram) != g_tessPrograms.end();
}

static bool hasWs2Uniforms(GLuint program) {
    if (program == 0) return false;
    std::lock_guard<std::mutex> lock(g_mutex);
    return g_ws2UniformPrograms.find(program) != g_ws2UniformPrograms.end();
}

static void APIENTRY ws2_glUniform1i(GLint location, GLint v0) {
    if (g_realGlUniform1i) g_realGlUniform1i(location, v0);
    if (g_currentProgram != 0 && location >= 0 && isCurrentProgramTessellated()) {
        GLint oitLoc = -1;
        {
            std::lock_guard<std::mutex> lock(g_mutex);
            auto it = g_ws2UniformPrograms.find(g_currentProgram);
            if (it != g_ws2UniformPrograms.end()) oitLoc = it->second.oitParamsLoc;
        }
        if (oitLoc >= 0 && location == oitLoc) {
            if (v0 == 7) { // OIT_KBUFFER_KEYS (Pass 1): latch fresh time & sea state ONCE per frame!
                if (!g_loggedOit7) { g_loggedOit7 = true; ws2Log("DIAG: Intercepted glUniform1i(uOITParams=7, OIT_KBUFFER_KEYS)"); }
                g_kbufferActive = true;
                g_latchedWs2Time = computeSmoothWs2Time();
                pollAndUploadLiveSeaState(g_currentProgram, true);
            } else if (v0 == 6) { // OIT_KBUFFER (Pass 2): re-upload 100% bit-identical state from Pass 1!
                if (!g_loggedOit6) { g_loggedOit6 = true; ws2Log("DIAG: Intercepted glUniform1i(uOITParams=6, OIT_KBUFFER)"); }
                g_kbufferActive = true;
                pollAndUploadLiveSeaState(g_currentProgram, false);
            }
        }
    }
}

static void APIENTRY ws2_glBindFramebuffer(GLenum target, GLuint framebuffer) {
    // Trace 1 single frame's FBO chain from water draw -> FBO 0 to locate SceneColor+SceneDepth FBO
    if (g_fboTraceState == 1 && (target == 0x8D40 || target == 0x8CA9)) {
        GLint prevFbo = 0, vp[4] = { 0, 0, 0, 0 }, depthType = 0, colType = 0;
        if (g_realGlGetIntegerv) {
            g_realGlGetIntegerv(0x8CA6 /*GL_DRAW_FRAMEBUFFER_BINDING*/, &prevFbo);
            g_realGlGetIntegerv(0x0BA2 /*GL_VIEWPORT*/, vp);
        }
        if (g_realGlGetFramebufferAttachmentParameteriv && prevFbo != 0) {
            g_realGlGetFramebufferAttachmentParameteriv(0x8CA9, 0x8D00 /*GL_DEPTH_ATTACHMENT*/, 0x8CD0, &depthType);
            g_realGlGetFramebufferAttachmentParameteriv(0x8CA9, 0x8CE0 /*GL_COLOR_ATTACHMENT0*/, 0x8CD0, &colType);
        }
        char buf[256];
        std::snprintf(buf, sizeof(buf), "FBO_TRACE: prevFbo=%d (vp=%dx%d col=0x%X dep=0x%X prog=%u) -> nextFbo=%u",
            prevFbo, vp[2], vp[3], colType, depthType, g_currentProgram, framebuffer);
        ws2Log(buf);
        if (framebuffer == 0) g_fboTraceState = 2;
    }
    // Render Path B GPU Sea Spray directly into Hytale's 3D SceneColor + SceneDepth FBO
    // (the first depth-buffered waterVp FBO after waterFbo, e.g. FBO 9 right after OITComposite!),
    // giving real 3D hardware depth occlusion against waves/boats/terrain + native Bloom/PostFX!
    if (g_waterDrawnThisFrame && !g_sprayDrawnThisFrame && (target == 0x8D40 || target == 0x8CA9)) {
        GLint prevFbo = 0, vp[4] = { 0, 0, 0, 0 }, depthType = 0, colType = 0;
        if (g_realGlGetIntegerv) {
            g_realGlGetIntegerv(0x8CA6 /*GL_DRAW_FRAMEBUFFER_BINDING*/, &prevFbo);
            g_realGlGetIntegerv(0x0BA2 /*GL_VIEWPORT*/, vp);
        }
        if (prevFbo != 0 && prevFbo != g_waterFbo &&
            vp[2] == g_waterVp[2] && vp[3] == g_waterVp[3] &&
            g_realGlGetFramebufferAttachmentParameteriv) {
            g_realGlGetFramebufferAttachmentParameteriv(0x8CA9, 0x8D00 /*GL_DEPTH_ATTACHMENT*/, 0x8CD0, &depthType);
            g_realGlGetFramebufferAttachmentParameteriv(0x8CA9, 0x8CE0 /*GL_COLOR_ATTACHMENT0*/, 0x8CD0, &colType);
            if (depthType != 0 && colType != 0) {
                g_sprayDrawnThisFrame = true;
                g_gpuSeaSpray.renderFrame(g_latchedWs2Time);
            }
        } else if (framebuffer == 0) {
            // Fallback if no intermediate depth-buffered scene FBO was encountered
            g_sprayDrawnThisFrame = true;
            g_gpuSeaSpray.renderFrame(g_latchedWs2Time);
        }
    }
    if (g_realGlBindFramebuffer) g_realGlBindFramebuffer(target, framebuffer);
    // Latch smooth QPC time + sea state ONCE per frame when binding backbuffer (FBO 0)!
    // Guarantees Pass 1 (OIT_KBUFFER_KEYS) and Pass 2 (OIT_KBUFFER) see 100% bit-identical wave depth,
    // while keeping GPU waves & Java server physics phase-locked to the exact millisecond!
    if (framebuffer == 0 && (target == 0x8D40 || target == 0x8CA9)) {
        g_fbo0Seen = true;
        g_waterDrawnThisFrame = false;
        g_sprayDrawnThisFrame = false;
        advanceWs2FrameState();
    }
}

static void APIENTRY ws2_glUseProgram(GLuint program) {
    bool switched = (program != g_currentProgram);
    g_currentProgram = program;
    if (g_realGlUseProgram) g_realGlUseProgram(program);
    if (program != 0 && hasWs2Uniforms(program)) {
        // When FBO-0 frame latching or K-Buffer OIT latching is active, NEVER advance state mid-frame!
        bool allowAdvance = (!g_fbo0Seen && !g_kbufferActive);
        if (allowAdvance && (switched || g_latchedWs2Time <= 0.0f)) {
            g_latchedWs2Time = computeSmoothWs2Time();
        }
        pollAndUploadLiveSeaState(program, allowAdvance);
    }
}

static void APIENTRY ws2_glDeleteProgram(GLuint program) {
    {
        std::lock_guard<std::mutex> lock(g_mutex);
        g_tessPrograms.erase(program);
        g_ws2UniformPrograms.erase(program);
        g_programShaders.erase(program);
    }
    if (g_realGlDeleteProgram) g_realGlDeleteProgram(program);
}

static GLenum patchModeIfTess(GLenum mode, const char* fnName) {
    if (mode == GL_TRIANGLES && isCurrentProgramTessellated()) {
        g_waterDrawnThisFrame = true;
        if (g_fboTraceState == 0) g_fboTraceState = 1;
        ensureGLFuncs();
        if (g_realGlGetIntegerv) {
            g_realGlGetIntegerv(0x8CA6 /*GL_DRAW_FRAMEBUFFER_BINDING*/, &g_waterFbo);
            g_realGlGetIntegerv(0x0BA2 /*GL_VIEWPORT*/, g_waterVp);
        }
        if (g_realGlGetIntegeri_v) {
            g_realGlGetIntegeri_v(0x8A28 /*GL_UNIFORM_BUFFER_BINDING*/, g_sceneDataBinding, &g_waterUbo);
        }
        if (g_realGlPatchParameteri) g_realGlPatchParameteri(GL_PATCH_VERTICES, 3);
        if (!g_loggedFirstTessDraw) {
            g_loggedFirstTessDraw = true;
            ws2Log(std::string("First tessellated water draw intercepted via ") + fnName + " (program #" + std::to_string(g_currentProgram) + ")");
        }
        return GL_PATCHES;
    }
    return mode;
}

extern "C" void APIENTRY ws2_glDrawElements(GLenum mode, GLsizei count, GLenum type, const void* indices) {
    if (!g_realGlDrawElements) return;
    g_realGlDrawElements(patchModeIfTess(mode, "glDrawElements"), count, type, indices);
}

extern "C" void APIENTRY ws2_glDrawArrays(GLenum mode, GLint first, GLsizei count) {
    if (!g_realGlDrawArrays) return;
    g_realGlDrawArrays(patchModeIfTess(mode, "glDrawArrays"), first, count);
}

static void APIENTRY ws2_glDrawRangeElements(GLenum mode, GLuint start, GLuint end, GLsizei count, GLenum type, const void* indices) {
    if (!g_realGlDrawRangeElements) return;
    g_realGlDrawRangeElements(patchModeIfTess(mode, "glDrawRangeElements"), start, end, count, type, indices);
}

static void APIENTRY ws2_glDrawRangeElementsBaseVertex(GLenum mode, GLuint start, GLuint end, GLsizei count, GLenum type, const void* indices, GLint basevertex) {
    if (!g_realGlDrawRangeElementsBaseVertex) return;
    g_realGlDrawRangeElementsBaseVertex(patchModeIfTess(mode, "glDrawRangeElementsBaseVertex"), start, end, count, type, indices, basevertex);
}

static void APIENTRY ws2_glDrawElementsBaseVertex(GLenum mode, GLsizei count, GLenum type, const void* indices, GLint basevertex) {
    if (!g_realGlDrawElementsBaseVertex) return;
    g_realGlDrawElementsBaseVertex(patchModeIfTess(mode, "glDrawElementsBaseVertex"), count, type, indices, basevertex);
}

static void APIENTRY ws2_glDrawElementsInstanced(GLenum mode, GLsizei count, GLenum type, const void* indices, GLsizei primcount) {
    if (!g_realGlDrawElementsInstanced) return;
    g_realGlDrawElementsInstanced(patchModeIfTess(mode, "glDrawElementsInstanced"), count, type, indices, primcount);
}

static void APIENTRY ws2_glDrawElementsInstancedBaseVertex(GLenum mode, GLsizei count, GLenum type, const void* indices, GLsizei primcount, GLint basevertex) {
    if (!g_realGlDrawElementsInstancedBaseVertex) return;
    g_realGlDrawElementsInstancedBaseVertex(patchModeIfTess(mode, "glDrawElementsInstancedBaseVertex"), count, type, indices, primcount, basevertex);
}

static void APIENTRY ws2_glMultiDrawElements(GLenum mode, const GLsizei* count, GLenum type, const void* const* indices, GLsizei drawcount) {
    if (!g_realGlMultiDrawElements) return;
    g_realGlMultiDrawElements(patchModeIfTess(mode, "glMultiDrawElements"), count, type, indices, drawcount);
}

static void APIENTRY ws2_glMultiDrawElementsBaseVertex(GLenum mode, const GLsizei* count, GLenum type, const void* const* indices, GLsizei drawcount, const GLint* basevertex) {
    if (!g_realGlMultiDrawElementsBaseVertex) return;
    g_realGlMultiDrawElementsBaseVertex(patchModeIfTess(mode, "glMultiDrawElementsBaseVertex"), count, type, indices, drawcount, basevertex);
}

static void APIENTRY ws2_glMultiDrawArrays(GLenum mode, const GLint* first, const GLsizei* count, GLsizei drawcount) {
    if (!g_realGlMultiDrawArrays) return;
    g_realGlMultiDrawArrays(patchModeIfTess(mode, "glMultiDrawArrays"), first, count, drawcount);
}

static void APIENTRY ws2_glDrawElementsIndirect(GLenum mode, GLenum type, const void* indirect) {
    if (!g_realGlDrawElementsIndirect) return;
    g_realGlDrawElementsIndirect(patchModeIfTess(mode, "glDrawElementsIndirect"), type, indirect);
}

static void APIENTRY ws2_glMultiDrawElementsIndirect(GLenum mode, GLenum type, const void* indirect, GLsizei drawcount, GLsizei stride) {
    if (!g_realGlMultiDrawElementsIndirect) return;
    g_realGlMultiDrawElementsIndirect(patchModeIfTess(mode, "glMultiDrawElementsIndirect"), type, indirect, drawcount, stride);
}

static void APIENTRY ws2_glDrawArraysIndirect(GLenum mode, const void* indirect) {
    if (!g_realGlDrawArraysIndirect) return;
    g_realGlDrawArraysIndirect(patchModeIfTess(mode, "glDrawArraysIndirect"), indirect);
}

extern "C" PROC WINAPI ws2_wglGetProcAddress(LPCSTR lpszProc) {
    if (!g_realWglGetProcAddress) return nullptr;
    PROC realProc = g_realWglGetProcAddress(lpszProc);
    if (!realProc || !lpszProc) return realProc;

    if (std::strcmp(lpszProc, "glShaderSource") == 0) {
        g_realGlShaderSource = reinterpret_cast<PFN_glShaderSource>(realProc);
        ensureGLFuncs();
        return reinterpret_cast<PROC>(ws2_glShaderSource);
    }
    if (std::strcmp(lpszProc, "glCompileShader") == 0) {
        g_realGlCompileShader = reinterpret_cast<PFN_glCompileShader>(realProc);
        return reinterpret_cast<PROC>(ws2_glCompileShader);
    }
    if (std::strcmp(lpszProc, "glAttachShader") == 0) {
        g_realGlAttachShader = reinterpret_cast<PFN_glAttachShader>(realProc);
        return reinterpret_cast<PROC>(ws2_glAttachShader);
    }
    if (std::strcmp(lpszProc, "glLinkProgram") == 0) {
        g_realGlLinkProgram = reinterpret_cast<PFN_glLinkProgram>(realProc);
        return reinterpret_cast<PROC>(ws2_glLinkProgram);
    }
    if (std::strcmp(lpszProc, "glUseProgram") == 0) {
        g_realGlUseProgram = reinterpret_cast<PFN_glUseProgram>(realProc);
        return reinterpret_cast<PROC>(ws2_glUseProgram);
    }
    if (std::strcmp(lpszProc, "glDeleteProgram") == 0) {
        g_realGlDeleteProgram = reinterpret_cast<PFN_glDeleteProgram>(realProc);
        return reinterpret_cast<PROC>(ws2_glDeleteProgram);
    }
    if (std::strcmp(lpszProc, "glUniform1i") == 0) {
        g_realGlUniform1i = reinterpret_cast<PFN_glUniform1i>(realProc);
        return reinterpret_cast<PROC>(ws2_glUniform1i);
    }
    if (std::strcmp(lpszProc, "glBindFramebuffer") == 0) {
        g_realGlBindFramebuffer = reinterpret_cast<PFN_glBindFramebuffer>(realProc);
        return reinterpret_cast<PROC>(ws2_glBindFramebuffer);
    }
    // CRITICAL: Intel OpenGL drivers return non-NULL from wglGetProcAddress("glDrawElements") / "glDrawArrays"!
    if (std::strcmp(lpszProc, "glDrawElements") == 0) {
        g_realGlDrawElements = reinterpret_cast<PFN_glDrawElements>(realProc);
        return reinterpret_cast<PROC>(ws2_glDrawElements);
    }
    if (std::strcmp(lpszProc, "glDrawArrays") == 0) {
        g_realGlDrawArrays = reinterpret_cast<PFN_glDrawArrays>(realProc);
        return reinterpret_cast<PROC>(ws2_glDrawArrays);
    }
    if (std::strcmp(lpszProc, "glDrawRangeElements") == 0) {
        g_realGlDrawRangeElements = reinterpret_cast<PFN_glDrawRangeElements>(realProc);
        return reinterpret_cast<PROC>(ws2_glDrawRangeElements);
    }
    if (std::strcmp(lpszProc, "glDrawRangeElementsBaseVertex") == 0) {
        g_realGlDrawRangeElementsBaseVertex = reinterpret_cast<PFN_glDrawRangeElementsBaseVertex>(realProc);
        return reinterpret_cast<PROC>(ws2_glDrawRangeElementsBaseVertex);
    }
    if (std::strcmp(lpszProc, "glDrawElementsBaseVertex") == 0) {
        g_realGlDrawElementsBaseVertex = reinterpret_cast<PFN_glDrawElementsBaseVertex>(realProc);
        return reinterpret_cast<PROC>(ws2_glDrawElementsBaseVertex);
    }
    if (std::strcmp(lpszProc, "glDrawElementsInstanced") == 0) {
        g_realGlDrawElementsInstanced = reinterpret_cast<PFN_glDrawElementsInstanced>(realProc);
        return reinterpret_cast<PROC>(ws2_glDrawElementsInstanced);
    }
    if (std::strcmp(lpszProc, "glDrawElementsInstancedBaseVertex") == 0) {
        g_realGlDrawElementsInstancedBaseVertex = reinterpret_cast<PFN_glDrawElementsInstancedBaseVertex>(realProc);
        return reinterpret_cast<PROC>(ws2_glDrawElementsInstancedBaseVertex);
    }
    if (std::strcmp(lpszProc, "glMultiDrawElements") == 0) {
        g_realGlMultiDrawElements = reinterpret_cast<PFN_glMultiDrawElements>(realProc);
        return reinterpret_cast<PROC>(ws2_glMultiDrawElements);
    }
    if (std::strcmp(lpszProc, "glMultiDrawElementsBaseVertex") == 0) {
        g_realGlMultiDrawElementsBaseVertex = reinterpret_cast<PFN_glMultiDrawElementsBaseVertex>(realProc);
        return reinterpret_cast<PROC>(ws2_glMultiDrawElementsBaseVertex);
    }
    if (std::strcmp(lpszProc, "glMultiDrawArrays") == 0) {
        g_realGlMultiDrawArrays = reinterpret_cast<PFN_glMultiDrawArrays>(realProc);
        return reinterpret_cast<PROC>(ws2_glMultiDrawArrays);
    }
    if (std::strcmp(lpszProc, "glDrawElementsIndirect") == 0) {
        g_realGlDrawElementsIndirect = reinterpret_cast<PFN_glDrawElementsIndirect>(realProc);
        return reinterpret_cast<PROC>(ws2_glDrawElementsIndirect);
    }
    if (std::strcmp(lpszProc, "glMultiDrawElementsIndirect") == 0) {
        g_realGlMultiDrawElementsIndirect = reinterpret_cast<PFN_glMultiDrawElementsIndirect>(realProc);
        return reinterpret_cast<PROC>(ws2_glMultiDrawElementsIndirect);
    }
    if (std::strcmp(lpszProc, "glDrawArraysIndirect") == 0) {
        g_realGlDrawArraysIndirect = reinterpret_cast<PFN_glDrawArraysIndirect>(realProc);
        return reinterpret_cast<PROC>(ws2_glDrawArraysIndirect);
    }
    return realProc;
}

static void initRealOpenGL(HMODULE selfModule) {
    char pathBuf[MAX_PATH] = {};
    GetModuleFileNameA(selfModule, pathBuf, MAX_PATH);
    g_baseDir = pathBuf;
    size_t slash = g_baseDir.find_last_of("\\/");
    if (slash != std::string::npos) g_baseDir.resize(slash);

    // Resolve %APPDATA%\Hytale\ws2_live_state.txt & ws2_shore_sdf.bin
    char appDataBuf[MAX_PATH] = {};
    DWORD appLen = GetEnvironmentVariableA("APPDATA", appDataBuf, MAX_PATH);
    if (appLen > 0 && appLen < MAX_PATH) {
        g_liveStatePath = std::string(appDataBuf) + "\\Hytale\\ws2_live_state.txt";
        g_shoreSdfPath  = std::string(appDataBuf) + "\\Hytale\\ws2_shore_sdf.bin";
        g_pilotKeysPath = std::string(appDataBuf) + "\\Hytale\\ws2_pilot_keys.txt";
    }

    {
        std::ofstream ofs(g_baseDir + "\\ws2_hook.log", std::ios::trunc);
        ofs << "[WaterSimV2-GL] Tessellated OpenGL 4.1 Proxy loaded from: " << g_baseDir << "\n";
    }

    g_realGL = LoadLibraryW(L"C:\\Windows\\System32\\opengl32.dll");
    if (!g_realGL) {
        ws2Log("FATAL: Could not load C:\\Windows\\System32\\opengl32.dll");
        return;
    }

    for (int i = 0; i < WS2_EXPORT_COUNT; ++i) {
        ws2_real_ptrs[i] = reinterpret_cast<void*>(GetProcAddress(g_realGL, ws2_export_names[i]));
    }
    g_realWglGetProcAddress = reinterpret_cast<PFN_wglGetProcAddress>(GetProcAddress(g_realGL, "wglGetProcAddress"));
    g_realGlDrawElements = reinterpret_cast<PFN_glDrawElements>(GetProcAddress(g_realGL, "glDrawElements"));
    g_realGlDrawArrays = reinterpret_cast<PFN_glDrawArrays>(GetProcAddress(g_realGL, "glDrawArrays"));
    g_realGlGenTextures = reinterpret_cast<PFN_glGenTextures>(GetProcAddress(g_realGL, "glGenTextures"));
    g_realGlBindTexture = reinterpret_cast<PFN_glBindTexture>(GetProcAddress(g_realGL, "glBindTexture"));
    g_realGlTexParameteri = reinterpret_cast<PFN_glTexParameteri>(GetProcAddress(g_realGL, "glTexParameteri"));
    g_realGlTexImage2D = reinterpret_cast<PFN_glTexImage2D>(GetProcAddress(g_realGL, "glTexImage2D"));
    g_realGlPixelStorei = reinterpret_cast<PFN_glPixelStorei>(GetProcAddress(g_realGL, "glPixelStorei"));
    g_realGlGetIntegerv = reinterpret_cast<PFN_glGetIntegerv>(GetProcAddress(g_realGL, "glGetIntegerv"));
    ws2Log("Resolved " + std::to_string(WS2_EXPORT_COUNT) + " System32 opengl32.dll exports (with ALL glDraw* + TCS/TES hooks).");
}

BOOL WINAPI DllMain(HINSTANCE hinstDLL, DWORD fdwReason, LPVOID) {
    if (fdwReason == DLL_PROCESS_ATTACH) {
        DisableThreadLibraryCalls(hinstDLL);
        initRealOpenGL(hinstDLL);
    } else if (fdwReason == DLL_PROCESS_DETACH && g_realGL) {
        FreeLibrary(g_realGL);
        g_realGL = nullptr;
    }
    return TRUE;
}
