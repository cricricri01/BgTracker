// Lanceur de BG Tracker pour Windows : charge le Java fourni a cote et demarre mac.Main dans ce processus. Une seule instance a la fois.
#include <windows.h>
#include <shlobj.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
typedef int(__cdecl *launch_t)(int, char **, int, const char **, int, const char **, const char *, const char *, const char *, const char *, unsigned char, unsigned char, unsigned char, int);
static char *cat(const char *a, const char *b, const char *c) { char *s = malloc(strlen(a) + strlen(b) + strlen(c) + 1); strcpy(s, a); strcat(s, b); strcat(s, c); return s; }
static int fail(const wchar_t *w) { MessageBoxW(0, w, L"BG Tracker", MB_ICONERROR); return 2; }
static HANDLE file(const wchar_t *p, DWORD access, DWORD how) { SECURITY_ATTRIBUTES s = {sizeof s, 0, TRUE}; return CreateFileW(p, access, FILE_SHARE_READ | FILE_SHARE_WRITE | FILE_SHARE_DELETE, &s, how, FILE_ATTRIBUTE_NORMAL, 0); }
int WINAPI wWinMain(HINSTANCE hi, HINSTANCE hp, PWSTR cmd, int show) {
  static wchar_t me[4096], data[4096], tmp[4096]; char dir[8192];
  if (FAILED(SHGetFolderPathW(0, CSIDL_APPDATA, 0, 0, data))) return fail(L"Dossier AppData introuvable."); wcscat(data, L"\\BG Tracker"); CreateDirectoryW(data, 0);
  CreateMutexW(0, FALSE, L"Local\\BGTrackerApp");
  if (GetLastError() == ERROR_ALREADY_EXISTS) { AllowSetForegroundWindow(ASFW_ANY); swprintf(tmp, 4096, L"%ls\\montrer", data); HANDLE h = file(tmp, GENERIC_WRITE, CREATE_ALWAYS); if (h != INVALID_HANDLE_VALUE) CloseHandle(h); return 0; }
  swprintf(tmp, 4096, L"%ls\\sortie.log", data); HANDLE out = file(tmp, GENERIC_WRITE, CREATE_ALWAYS), in = file(L"NUL", GENERIC_READ, OPEN_EXISTING);
  if (out != INVALID_HANDLE_VALUE) { SetStdHandle(STD_OUTPUT_HANDLE, out); SetStdHandle(STD_ERROR_HANDLE, out); } SetStdHandle(STD_INPUT_HANDLE, in);
  if (!GetModuleFileNameW(0, me, 4096)) return 2; wchar_t *q = wcsrchr(me, L'\\'); if (q) *q = 0;
  BOOL lost = FALSE; if (!WideCharToMultiByte(CP_ACP, WC_NO_BEST_FIT_CHARS, me, -1, dir, sizeof dir, 0, &lost) || lost) { if (GetShortPathNameW(me, tmp, 4096)) wcscpy(me, tmp); lost = FALSE; if (!WideCharToMultiByte(CP_ACP, WC_NO_BEST_FIT_CHARS, me, -1, dir, sizeof dir, 0, &lost) || lost) return fail(L"BG Tracker ne peut pas d\u00e9marrer depuis ce dossier : son nom contient des caract\u00e8res que Java ne sait pas lire."); }
  char *java = cat(dir, "\\runtime", ""), *app = cat(dir, "\\app", ""), *a[40]; int k = 0;
  a[k++] = cat(java, "\\bin\\javaw.exe", ""); a[k++] = "--enable-preview"; a[k++] = "--enable-native-access=ALL-UNNAMED"; a[k++] = "--add-exports=java.desktop/sun.awt=ALL-UNNAMED"; a[k++] = "--add-opens=java.desktop/sun.awt=ALL-UNNAMED"; a[k++] = "--add-opens=java.desktop/sun.awt.windows=ALL-UNNAMED";
  a[k++] = "-Xmx768m"; a[k++] = "-Dfile.encoding=UTF-8"; a[k++] = "-Dstdout.encoding=UTF-8"; a[k++] = "-Dstderr.encoding=UTF-8"; a[k++] = cat("-Dbg.assets=", app, "\\assets"); a[k++] = cat("-Dbg.node=", app, "\\node.exe");
  char *more = getenv("BG_OPTS"); if (more) for (char *t = strtok(strdup(more), " "); t && k < 34; t = strtok(0, " ")) a[k++] = t;
  a[k++] = "-cp"; { char *c = cat(app, "\\bgtracker.jar;", app); c = cat(c, "\\jmdns.jar;", app); c = cat(c, "\\slf4j-api.jar;", app); a[k++] = cat(c, "\\slf4j-nop.jar", ""); } a[k++] = "mac.Main"; a[k] = 0;
  swprintf(tmp, 4096, L"%ls\\runtime\\bin", me); SetDllDirectoryW(tmp); wcscat(tmp, L"\\jli.dll"); HMODULE h = LoadLibraryExW(tmp, 0, LOAD_WITH_ALTERED_SEARCH_PATH);
  launch_t f = h ? (launch_t)(void *)GetProcAddress(h, "JLI_Launch") : 0; if (!f) return fail(L"Java est absent ou ab\u00eem\u00e9. R\u00e9installe BG Tracker.");
  return f(k, a, 0, 0, 0, 0, "", "", "java", "java", 0, 0, 1, 0);
}
