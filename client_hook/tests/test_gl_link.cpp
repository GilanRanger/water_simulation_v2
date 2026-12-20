#include <windows.h>
#include <cstdio>
#include <fstream>
#include <sstream>
#include <string>

typedef unsigned int GLuint;
typedef int GLsizei;
typedef int GLint;
typedef unsigned int GLenum;
typedef char GLchar;

#define GL_VERTEX_SHADER   0x8B31
#define GL_FRAGMENT_SHADER 0x8B30
#define GL_COMPILE_STATUS  0x8B81
#define GL_LINK_STATUS     0x8B82
#define GL_INFO_LOG_LENGTH 0x8B84

typedef HGLRC (WINAPI *PFN_wglCreateContext)(HDC);
typedef BOOL  (WINAPI *PFN_wglMakeCurrent)(HDC, HGLRC);
typedef BOOL  (WINAPI *PFN_wglDeleteContext)(HGLRC);
typedef PROC  (WINAPI *PFN_wglGetProcAddress)(LPCSTR);
typedef const unsigned char* (APIENTRY *PFN_glGetString)(GLenum);
typedef GLuint (APIENTRY *PFN_glCreateShader)(GLenum);
typedef void   (APIENTRY *PFN_glShaderSource)(GLuint, GLsizei, const GLchar* const*, const GLint*);
typedef void   (APIENTRY *PFN_glCompileShader)(GLuint);
typedef void   (APIENTRY *PFN_glGetShaderiv)(GLuint, GLenum, GLint*);
typedef void   (APIENTRY *PFN_glGetShaderInfoLog)(GLuint, GLsizei, GLsizei*, GLchar*);
typedef GLuint (APIENTRY *PFN_glCreateProgram)(void);
typedef void   (APIENTRY *PFN_glAttachShader)(GLuint, GLuint);
typedef void   (APIENTRY *PFN_glLinkProgram)(GLuint);
typedef void   (APIENTRY *PFN_glGetProgramiv)(GLuint, GLenum, GLint*);
typedef void   (APIENTRY *PFN_glGetProgramInfoLog)(GLuint, GLsizei, GLsizei*, GLchar*);

static std::string readAll(const std::string& p) {
    std::ifstream f(p, std::ios::binary);
    std::ostringstream ss;
    ss << f.rdbuf();
    return ss.str();
}

static void replaceAll(std::string& s, const std::string& a, const std::string& b) {
    size_t pos = 0;
    while ((pos = s.find(a, pos)) != std::string::npos) {
        s.replace(pos, a.size(), b);
        pos += b.size();
    }
}

int main(int argc, char** argv) {
    if (argc < 4) {
        std::printf("Usage: test_gl_link <proxy_opengl32.dll> <dump_vs.glsl> <dump_fs.glsl>\n");
        return 1;
    }

    HMODULE gl = LoadLibraryA(argv[1]);
    if (!gl) { std::printf("FAIL: LoadLibrary(%s) failed\n", argv[1]); return 1; }

    auto pCreateCtx = (PFN_wglCreateContext)GetProcAddress(gl, "wglCreateContext");
    auto pMakeCur   = (PFN_wglMakeCurrent)GetProcAddress(gl, "wglMakeCurrent");
    auto pDelCtx    = (PFN_wglDeleteContext)GetProcAddress(gl, "wglDeleteContext");
    auto pGetProc   = (PFN_wglGetProcAddress)GetProcAddress(gl, "wglGetProcAddress");
    auto pGetStr    = (PFN_glGetString)GetProcAddress(gl, "glGetString");

    WNDCLASSA wc = {};
    wc.lpfnWndProc = DefWindowProcA;
    wc.hInstance = GetModuleHandleA(nullptr);
    wc.lpszClassName = "Ws2GlTestWnd";
    RegisterClassA(&wc);
    HWND hwnd = CreateWindowA("Ws2GlTestWnd", "Ws2Test", WS_OVERLAPPEDWINDOW, 0, 0, 64, 64, nullptr, nullptr, wc.hInstance, nullptr);
    HDC hdc = GetDC(hwnd);
    PIXELFORMATDESCRIPTOR pfd = { sizeof(pfd), 1, PFD_DRAW_TO_WINDOW | PFD_SUPPORT_OPENGL, PFD_TYPE_RGBA, 32 };
    int pf = ChoosePixelFormat(hdc, &pfd);
    SetPixelFormat(hdc, pf, &pfd);
    HGLRC ctx = pCreateCtx(hdc);
    if (!ctx || !pMakeCur(hdc, ctx)) {
        std::printf("SKIP/FAIL: Could not create OpenGL context (headless/sandbox GPU unavailable)\n");
        return 2;
    }

    std::printf("GL Version: %s\n", pGetStr(0x1F02));

    auto pCreateShader  = (PFN_glCreateShader)pGetProc("glCreateShader");
    auto pShaderSource  = (PFN_glShaderSource)pGetProc("glShaderSource");
    auto pCompileShader = (PFN_glCompileShader)pGetProc("glCompileShader");
    auto pGetShaderiv   = (PFN_glGetShaderiv)pGetProc("glGetShaderiv");
    auto pGetShaderLog  = (PFN_glGetShaderInfoLog)pGetProc("glGetShaderInfoLog");
    auto pCreateProgram = (PFN_glCreateProgram)pGetProc("glCreateProgram");
    auto pAttachShader  = (PFN_glAttachShader)pGetProc("glAttachShader");
    auto pLinkProgram   = (PFN_glLinkProgram)pGetProc("glLinkProgram");
    auto pGetProgramiv  = (PFN_glGetProgramiv)pGetProc("glGetProgramiv");
    auto pGetProgramLog = (PFN_glGetProgramInfoLog)pGetProc("glGetProgramInfoLog");

    // Reconstruct clean retail ALPHA_BLEND=1, ANIMATED=0, USE_SCENE_DATA_OVERRIDE=0 VS & FS from debug_dump
    std::string vs = readAll(argv[2]);
    std::string fs = readAll(argv[3]);

    // Cleanly reconstruct vanilla ALPHA_BLEND=1, ANIMATED=0, USE_SCENE_DATA_OVERRIDE=0 retail VS & FS
    auto eraseExactRange = [](std::string& s, const std::string& startMark, const std::string& endMark, bool includeEnd) {
        size_t a = s.find(startMark);
        if (a == std::string::npos) return;
        size_t b = s.find(endMark, a);
        if (b == std::string::npos) return;
        s.erase(a, (b - a) + (includeEnd ? endMark.size() : 0));
    };

    eraseExactRange(vs, "// ============================================================================", "void main()", false);
    replaceAll(vs, "flat out int vWs2PatchKind;\nout vec3 vWs2BasePosWS;\nout float vWs2EffectParam;\n", "");
    replaceAll(vs, "vWs2PatchKind = 0; vWs2BasePosWS = vec3(0.0); vWs2EffectParam = 1.0;\n", "");
    replaceAll(vs, "vWs2BasePosWS = positionWS.xyz;\n", "");
    eraseExactRange(vs, "    vWs2WaveHeight = 0.0;", "\n", true);
    {
        size_t a = vs.find("if (effectID == EFFECT_WATER || effectID == EFFECT_WATERENVIRONMENTCOLOR");
        size_t b = vs.find("positionWS.y += fluidOffset * waveFadeOut;", a);
        if (a != std::string::npos && b != std::string::npos) {
            size_t c = vs.find('}', b);
            if (c != std::string::npos) {
                vs.replace(a, (c - a) + 1, "positionWS.y += fluidOffset * waveFadeOut;");
            }
        }
    }
    replaceAll(vs, "float maxDistanceForWaves = WS2_MAX_WAVE_DIST;", "float maxDistanceForWaves = 64.0;");
    replaceAll(vs, "float maxDistanceForWaves = 220.0;", "float maxDistanceForWaves = 64.0;");
    replaceAll(vs, "#define ALPHA_TEST 1", "#define ALPHA_TEST 0");
    replaceAll(vs, "#define ALPHA_BLEND 0", "#define ALPHA_BLEND 1");
    replaceAll(vs, "#define ANIMATED 1", "#define ANIMATED 0");
    replaceAll(vs, "#define USE_SCENE_DATA_OVERRIDE 1", "#define USE_SCENE_DATA_OVERRIDE 0");

    eraseExactRange(fs, "// ============================================================================", "void main()", false);
    eraseExactRange(fs, "bentNormal = ws2BendNormalForSSR", "\n", true);
    eraseExactRange(fs, "outColor0.rgb = ws2ApplySeaOfThievesWater", "\n", true);
    eraseExactRange(fs, "outColor0.a = ws2ComputeShoreAlpha", "\n", true);
    replaceAll(fs, "#define ALPHA_TEST 1", "#define ALPHA_TEST 0");
    replaceAll(fs, "#define ALPHA_BLEND 0", "#define ALPHA_BLEND 1");
    replaceAll(fs, "#define ANIMATED 1", "#define ANIMATED 0");
    replaceAll(fs, "#define USE_SCENE_DATA_OVERRIDE 1", "#define USE_SCENE_DATA_OVERRIDE 0");
    replaceAll(fs, "#define USE_OIT 1", "#define USE_OIT 0");

    GLuint vsId = pCreateShader(GL_VERTEX_SHADER);
    const char* vsPtr = vs.c_str();
    GLint vsLen = (GLint)vs.size();
    pShaderSource(vsId, 1, &vsPtr, &vsLen);
    pCompileShader(vsId);

    GLuint fsId = pCreateShader(GL_FRAGMENT_SHADER);
    const char* fsPtr = fs.c_str();
    GLint fsLen = (GLint)fs.size();
    pShaderSource(fsId, 1, &fsPtr, &fsLen);
    pCompileShader(fsId);

    GLuint prog = pCreateProgram();
    pAttachShader(prog, vsId);
    pAttachShader(prog, fsId);
    pLinkProgram(prog);
    // Regression test: Hytale calls glLinkProgram multiple times on the same program!
    pLinkProgram(prog);

    GLint linked = 0;
    pGetProgramiv(prog, GL_LINK_STATUS, &linked);
    std::printf("Program Link Status: %s\n", linked ? "PASS (GL_TRUE)" : "FAIL (GL_FALSE)");
    if (!linked) {
        GLint ll = 0;
        pGetProgramiv(prog, GL_INFO_LOG_LENGTH, &ll);
        std::string log(ll > 0 ? ll : 1, '\0');
        if (ll > 0) pGetProgramLog(prog, ll, nullptr, log.data());
        std::printf("Program Log:\n%s\n", log.c_str());
    } else {
        // Test BOTH GetProcAddress("glDrawElements") and wglGetProcAddress("glDrawElements") on the tessellated program!
        typedef void (APIENTRY *PFN_glUseProgram)(GLuint);
        typedef void (APIENTRY *PFN_glDrawElements)(GLenum, GLsizei, GLenum, const void*);
        typedef GLenum (APIENTRY *PFN_glGetError)(void);
        typedef void (APIENTRY *PFN_glGenVertexArrays)(GLsizei, GLuint*);
        typedef void (APIENTRY *PFN_glBindVertexArray)(GLuint);
        auto pUseProg = (PFN_glUseProgram)pGetProc("glUseProgram");
        auto pDrawViaWgl = (PFN_glDrawElements)pGetProc("glDrawElements");
        auto pDrawViaExport = (PFN_glDrawElements)GetProcAddress(gl, "glDrawElements");
        auto pGetErr = (PFN_glGetError)GetProcAddress(gl, "glGetError");
        auto pGenVAO = (PFN_glGenVertexArrays)pGetProc("glGenVertexArrays");
        auto pBindVAO = (PFN_glBindVertexArray)pGetProc("glBindVertexArray");

        std::printf("wglGetProcAddress(\"glDrawElements\") returned: %p\n", (void*)pDrawViaWgl);
        GLuint vao = 0;
        pGenVAO(1, &vao);
        pBindVAO(vao);
        pUseProg(prog);
        while (pGetErr() != 0) {}

        unsigned int idx[3] = {0, 1, 2};
        if (pDrawViaWgl) {
            pDrawViaWgl(0x0004 /* GL_TRIANGLES */, 3, 0x1405 /* GL_UNSIGNED_INT */, idx);
            GLenum err = pGetErr();
            std::printf("Draw via wglGetProcAddress(glDrawElements, GL_TRIANGLES) -> glGetError=0x%X (%s)\n", err, err == 0 ? "PASS" : "FAIL");
            if (err != 0) linked = 0;
        }
        pDrawViaExport(0x0004 /* GL_TRIANGLES */, 3, 0x1405 /* GL_UNSIGNED_INT */, idx);
        GLenum err2 = pGetErr();
        std::printf("Draw via Export(glDrawElements, GL_TRIANGLES) -> glGetError=0x%X (%s)\n", err2, err2 == 0 ? "PASS" : "FAIL");
        if (err2 != 0) linked = 0;
    }

    pMakeCur(nullptr, nullptr);
    pDelCtx(ctx);
    ReleaseDC(hwnd, hdc);
    DestroyWindow(hwnd);
    return linked ? 0 : 1;
}
