// Lanceur de BG Tracker.app : charge le Java fourni dans l'appli et demarre mac.Main dans ce processus.
#include <dlfcn.h>
#include <limits.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#ifdef __APPLE__
extern int _NSGetExecutablePath(char *, unsigned *);
#define JLI "/lib/libjli.dylib"
#else
#define JLI "/lib/libjli.so"
#endif
typedef int (*launch_t)(int, char **, int, const char **, int, const char **, const char *, const char *, const char *, const char *, unsigned char, unsigned char, unsigned char, int);
static char *cat(const char *a, const char *b, const char *c) { char *s = malloc(strlen(a) + strlen(b) + strlen(c) + 1); strcpy(s, a); strcat(s, b); strcat(s, c); return s; }
int main(int argc, char **argv) {
  char raw[PATH_MAX], me[PATH_MAX];
#ifdef __APPLE__
  unsigned n = sizeof raw; if (_NSGetExecutablePath(raw, &n)) return 2;
#else
  strncpy(raw, "/proc/self/exe", sizeof raw);
#endif
  if (!realpath(raw, me)) return 2;
  char *p = strrchr(me, '/'); *p = 0; p = strrchr(me, '/'); *p = 0; // .../Contents
  const char *home = getenv("HOME");
  if (home && !getenv("BG_CONSOLE")) { char *d = cat(home, "/Library/Logs/BG Tracker.log", ""); if (freopen(d, "w", stdout)) { dup2(fileno(stdout), 2); setvbuf(stdout, 0, _IOLBF, 0); } }
  char *java = cat(me, "/runtime/Contents/Home", ""), *res = cat(me, "/Resources", "");
  char *a[32]; int k = 0; a[k++] = cat(java, "/bin/java", "");
  a[k++] = "--enable-preview"; a[k++] = "--enable-native-access=ALL-UNNAMED"; a[k++] = "-Xmx768m"; a[k++] = "-Dfile.encoding=UTF-8"; a[k++] = "-Dstdout.encoding=UTF-8"; a[k++] = "-Dstderr.encoding=UTF-8";
  a[k++] = "-Dapple.awt.application.name=BG Tracker"; a[k++] = "-Dapple.awt.application.appearance=NSAppearanceNameDarkAqua"; a[k++] = cat("-Dbg.assets=", res, "/assets"); a[k++] = cat("-Dbg.node=", res, "/node"); { char *q = strrchr(me, '/'); *q = 0; a[k++] = cat("-Dbg.app=", me, ""); *q = '/'; }
  char *more = getenv("BG_OPTS"); if (more) for (char *t = strtok(strdup(more), " "); t && k < 28; t = strtok(0, " ")) a[k++] = t;
  a[k++] = "-cp"; a[k++] = cat(res, "/bgtracker.jar", ""); a[k++] = "mac.Main"; a[k] = 0;
  void *h = dlopen(cat(java, JLI, ""), RTLD_NOW | RTLD_GLOBAL); launch_t f = h ? (launch_t)dlsym(h, "JLI_Launch") : 0;
  if (f) return f(k, a, 0, 0, 0, 0, "", "", "java", "java", 0, 0, 0, 0);
  fprintf(stderr, "libjli : %s\n", dlerror()); execv(a[0], a); perror("java"); return 3;
}
