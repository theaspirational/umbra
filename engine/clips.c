// SPDX-License-Identifier: MPL-2.0
// The whole surface between the game and CLIPS. Text goes in, JSON comes out.
// Every system call is answered here, so the module imports nothing: it has no
// clock, no files, no random numbers and no way to reach the page.
#include "clips.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <math.h>
#include <time.h>
#include <unistd.h>

#define API(name) __attribute__((export_name(#name)))
#define ROOM 262144 // bytes of output kept from one call

static char *in, *out;
static size_t inSize, used, outSize;
static double work, budget;
static size_t answer_at; // where the answer begins, after anything the rules printed
static int spent;

static void add(const char *s, size_t n) {
  if (used + n > ROOM) n = ROOM - used;
  if (used + n + 1 > outSize) {
    outSize = (used + n + 1) * 2;
    out = realloc(out, outSize);
    if (!out) __builtin_trap();
  }
  memcpy(out + used, s, n);
  used += n;
  out[used] = 0;
}
static void say(const char *s) { add(s, strlen(s)); }

static void quote(const char *s) {
  char u[8];
  say("\"");
  for (; *s; s++) {
    unsigned char k = (unsigned char)*s;
    if (k == '"' || k == '\\') { u[0] = '\\'; u[1] = (char)k; add(u, 2); }
    else if (k < 32) { snprintf(u, sizeof u, "\\u%04x", k); say(u); }
    else add(s, 1);
  }
  say("\"");
}
static void value(CLIPSValue *v) {
  char s[40];
  switch (v->header->type) {
    case INTEGER_TYPE: snprintf(s, sizeof s, "%lld", v->integerValue->contents); say(s); break;
    case FLOAT_TYPE:
      if (!isfinite(v->floatValue->contents)) { say("null"); break; }
      snprintf(s, sizeof s, "%.17g", v->floatValue->contents); say(s); break;
    case MULTIFIELD_TYPE:
      say("[");
      for (size_t i = 0; i < v->multifieldValue->length; i++) {
        if (i) say(",");
        value(&v->multifieldValue->contents[i]);
      }
      say("]"); break;
    case SYMBOL_TYPE: case STRING_TYPE:
      if (!strcmp(v->lexemeValue->contents, "TRUE")) say("true");
      else if (!strcmp(v->lexemeValue->contents, "FALSE")) say("false");
      else quote(v->lexemeValue->contents);
      break;
    default: say("null");
  }
}
static void facts(Environment *e, double after) { // [["name",{"slot":value}],...]
  bool first = true;
  say("[");
  for (Fact *f = GetNextFact(e, NULL); f; f = GetNextFact(e, f)) {
    if ((double)FactIndex(f) <= after) continue;
    CLIPSValue names, v;
    say(first ? "[" : ",[");
    first = false;
    quote(DeftemplateName(FactDeftemplate(f)));
    say(",{");
    FactSlotNames(f, &names);
    for (size_t i = 0; i < names.multifieldValue->length; i++) {
      const char *slot = names.multifieldValue->contents[i].lexemeValue->contents;
      if (i) say(",");
      quote(slot);
      say(":");
      GetFactSlot(f, slot, &v);
      value(&v);
    }
    say("}]");
  }
  say("]");
}
static double last(Environment *e) {
  double n = 0;
  for (Fact *f = GetNextFact(e, NULL); f; f = GetNextFact(e, f)) n = (double)FactIndex(f);
  return n;
}
static void sweep(Environment *e, double tables) {
  for (Fact *f = GetNextFact(e, NULL), *next; f; f = next) {
    next = GetNextFact(e, f);
    if ((double)FactIndex(f) > tables) Retract(f);
  }
}
// CLIPS calls this from every loop, function call and firing.
static void tired(Environment *e, void *context) {
  (void)context;
  if (++work <= budget) return;
  spent = 1;
  SetHaltExecution(e, true);
  SetHaltRules(e, true);
}
static void ready(Environment *e, double limit) {
  used = answer_at = 0; work = 0; budget = limit; spent = 0;
  if (!out) say("");
  *out = 0;
  SetHaltExecution(e, false);
  SetHaltRules(e, false);
  SetEvaluationError(e, false);
}

static bool hears(Environment *e, const char *name, void *context) {
  (void)e; (void)context;
  return !strcmp(name, STDOUT) || !strcmp(name, STDERR) || !strcmp(name, STDWRN) || !strcmp(name, "t");
}
static void hear(Environment *e, const char *name, const char *s, void *context) {
  (void)e; (void)name; (void)context;
  if (used < ROOM / 2) say(s); // a long trace leaves room for the answer
}

API(buffer) char *buffer(size_t n) {
  if (n + 1 > inSize) { free(in); in = malloc(inSize = n + 1); if (!in) __builtin_trap(); }
  in[n] = 0;
  return in;
}
API(text) const char *text(void) { return out; }
API(length) size_t length(void) { return used; }
API(said) size_t said(void) { return answer_at; }
API(halted) int halted(void) { return spent; }

API(create) Environment *create(void) {
  static const char *closed[] = { "exit", "system", "open", "close", "remove", "rename", "flush", "rewind", "seek", "tell",
    "chdir", "batch", "batch*", "load", "load*", "save", "bload", "bsave", "load-facts", "save-facts", "bload-facts", "bsave-facts",
    "dribble-on", "dribble-off", "clear", "reset", "run", "read", "readline", "get-char", "read-number", "unget-char",
    "time", "local-time", "gm-time", "random", "seed", "gensym", "gensym*", "setgen", "timer", "build", "constructs-to-c", 0 };
  Environment *e = CreateEnvironment();
  if (!e) __builtin_trap();
  AddRouter(e, "page", 90, hears, hear, NULL, NULL, NULL, NULL);
  AddPeriodicFunction(e, "tired", tired, 0, NULL);
  for (int i = 0; closed[i]; i++) RemoveUDF(e, closed[i]);
  return e;
}
API(destroy) void destroy(Environment *e) { // without Clear this never ends once rules have matched
  ready(e, 1e12);
  Clear(e);
  DestroyEnvironment(e);
}

// Reads constructs from the buffer. What went wrong is in the text.
API(load) int load(Environment *e, size_t n) {
  ready(e, 1e12);
  return LoadFromString(e, in, n);
}
// Puts the tables down and lists them. Facts after the returned index belong to one question.
API(start) double start(Environment *e) {
  ready(e, 1e12);
  Reset(e);
  used = 0;
  facts(e, 0);
  return last(e);
}
// One question: a line per fact goes in, the rules run, the facts they
// concluded come out, and nothing of it stays. Returns the number of firings, or -1 for a bad fact
// or a rule that failed; the reason is in the text.
API(decide) int decide(Environment *e, double tables, size_t n, int rules, double limit) {
  ready(e, limit);
  for (char *s = in, *end = in + n; s < end;) {
    char *stop = memchr(s, '\n', (size_t)(end - s));
    if (!stop) stop = end;
    *stop = 0;
    if (*s && !AssertString(e, s) && GetAssertStringError(e) != ASE_NO_ERROR) { sweep(e, tables); return -1; }
    s = stop + 1;
  }
  double asked = last(e);
  int fired = (int)Run(e, rules);
  if (!spent && (GetEvaluationError(e) || GetHaltExecution(e))) { sweep(e, tables); return -1; } // such as a division by zero
  if (GetNextActivation(e, NULL)) spent = 1;
  answer_at = used;
  facts(e, asked);
  SetHaltExecution(e, false);
  sweep(e, tables);
  return fired;
}
// For the console: one expression, answered in plain text.
API(answer) int answer(Environment *e, size_t n, double limit) {
  CLIPSValue v;
  (void)n;
  ready(e, limit);
  EvalError bad = Eval(e, in, &v);
  if (bad == EE_NO_ERROR && v.header->type != VOID_TYPE) {
    if (used && out[used - 1] != '\n') say("\n");
    WriteCLIPSValue(e, STDOUT, &v);
  }
  SetHaltExecution(e, false);
  return bad == EE_NO_ERROR;
}

// ---------- what CLIPS or the C library would ask a computer for ----------
void FactFileCommandDefinitions(Environment *e) { (void)e; } // factfile.c is left out
void exit(int code) { (void)code; __builtin_trap(); }
int system(const char *s) { (void)s; return -1; }
int printf(const char *restrict s, ...) { (void)s; return 0; }
int remove(const char *s) { (void)s; return -1; }
int rename(const char *a, const char *b) { (void)a; (void)b; return -1; }
int chdir(const char *s) { (void)s; return -1; }
char *getcwd(char *s, size_t n) { (void)s; (void)n; return NULL; }
FILE *fopen(const char *restrict a, const char *restrict b) { (void)a; (void)b; return NULL; }
int fclose(FILE *f) { (void)f; return 0; }
int fflush(FILE *f) { (void)f; return 0; }
int fseek(FILE *f, long n, int from) { (void)f; (void)n; (void)from; return -1; }
long ftell(FILE *f) { (void)f; return -1; }
void rewind(FILE *f) { (void)f; }
int ferror(FILE *f) { (void)f; return 1; }
int getc(FILE *f) { (void)f; return EOF; }
int ungetc(int c, FILE *f) { (void)c; (void)f; return EOF; }
size_t fread(void *restrict p, size_t a, size_t b, FILE *restrict f) { (void)p; (void)a; (void)b; (void)f; return 0; }
int fputs(const char *restrict s, FILE *restrict f) { (void)s; (void)f; return 0; }
time_t time(time_t *t) { if (t) *t = 0; return 0; }
int fprintf(FILE *restrict f, const char *restrict s, ...) { (void)f; (void)s; return 0; }
#define WASI(name) __imported_wasi_snapshot_preview1_##name
#define NO 52 // "not supported"
_Noreturn void WASI(proc_exit)(int32_t code) { (void)code; __builtin_trap(); }
int32_t WASI(environ_get)(int32_t a, int32_t b) { (void)a; (void)b; return NO; }
int32_t WASI(environ_sizes_get)(int32_t a, int32_t b) { *(int32_t *)a = *(int32_t *)b = 0; return 0; }
int32_t WASI(fd_close)(int32_t f) { (void)f; return NO; }
int32_t WASI(fd_fdstat_get)(int32_t f, int32_t s) { (void)f; (void)s; return NO; }
int32_t WASI(fd_read)(int32_t f, int32_t v, int32_t n, int32_t r) { (void)f; (void)v; (void)n; (void)r; return NO; }
int32_t WASI(fd_write)(int32_t f, int32_t v, int32_t n, int32_t r) { (void)f; (void)v; (void)n; (void)r; return NO; }
int32_t WASI(fd_seek)(int32_t f, int64_t d, int32_t w, int32_t r) { (void)f; (void)d; (void)w; (void)r; return NO; }
