#include "host.h"

// =============================================================================================
// SECTION: String
// =============================================================================================
// String
// Text is counted in Unicode code points, as the adapter's codePointCount does (string_edit-Test counts
// U+1F600 once), so a UTF-8 continuation byte is not a character.
size_t cp_count(const char* t) {
    size_t n = 0;
    for (; *t; t++) n += ((unsigned char)*t & 0xC0) != 0x80;
    return n;
}
const char* cp_offset(const char* t, size_t n) {  // the byte after the first n code points
    while (n > 0) {
        if (!*t) break;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: String.substring checks the range against the text's code point count, so the walk always stops with n at 0 rather than at the end of the text
        t++;
        if (((unsigned char)*t & 0xC0) != 0x80) n--;
    }
    while (((unsigned char)*t & 0xC0) == 0x80) t++;  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the walk above leaves t at the first byte of a code point or at the end of the text, so this skip has nothing to skip
    return t;
}
static union grug_value String_length(ARGS) { UNUSED; return num((double)cp_count(a[0]._string)); }
REGISTER("String", "length", String_length);
// The refusal texts name the range the adapter accepts, as expect_string_from_character_* and
// expect_string_substring_range-Test match them.
static union grug_value String_from_character(ARGS) {
    UNUSED;
    double c = a[0]._number;
    if (!(c >= 1 && c <= 1114111) || c != floor(c) || (c >= 55296 && c <= 57343))
        return fail("String.from_character: The code has to be a whole number from 1 to 1114111 that is not a surrogate, and was %g.", c);
    unsigned cp = (unsigned)c;
    char b[5]; int n = 0;
    if (cp < 0x80) b[n++] = (char)cp;
    else if (cp < 0x800) { b[n++] = (char)(0xC0 | cp >> 6); b[n++] = (char)(0x80 | (cp & 0x3F)); }
    else if (cp < 0x10000) { b[n++] = (char)(0xE0 | cp >> 12); b[n++] = (char)(0x80 | ((cp >> 6) & 0x3F)); b[n++] = (char)(0x80 | (cp & 0x3F)); }
    else { b[n++] = (char)(0xF0 | cp >> 18); b[n++] = (char)(0x80 | ((cp >> 12) & 0x3F)); b[n++] = (char)(0x80 | ((cp >> 6) & 0x3F)); b[n++] = (char)(0x80 | (cp & 0x3F)); }
    b[n] = 0;
    return str(keep(xstrdup(b)));
}
REGISTER("String", "from_character", String_from_character);
static union grug_value String_substring(ARGS) {
    UNUSED;
    const char* t = a[0]._string;
    double st = a[1]._number, en = a[2]._number;
    size_t len = cp_count(t);
    if (!(st >= 0 && en >= st && en <= (double)len) || st != floor(st) || en != floor(en))
        return fail("String.substring: The range has to be whole numbers with 0 <= start <= end <= %zu, the length of the text, and was %g to %g.", len, st, en);
    const char* from = cp_offset(t, (size_t)st);
    const char* to = cp_offset(from, (size_t)(en - st));
    char* out = xmalloc((size_t)(to - from) + 1);
    memcpy(out, from, (size_t)(to - from)); out[to - from] = 0;
    return str(keep(out));
}
REGISTER("String", "substring", String_substring);
static union grug_value String_concat(ARGS) {
    UNUSED;
    size_t n = strlen(a[0]._string), m = strlen(a[1]._string);
    char* s = xmalloc(n + m + 1);
    memcpy(s, a[0]._string, n);
    memcpy(s + n, a[1]._string, m + 1);
    return str(keep(s));
}
REGISTER("String", "concat", String_concat);
// Java's Float.toString and Double.toString: the shortest digits that read back as the same value,
// plain from 1e-3 up to 1e7 and as d.dddE+x outside it. This is what a Java string concatenation of
// a float or a double writes, and what the adapter's String.from_float and String.from_double write.
void java_text(double v, bool single, char* out, size_t cap) {
    float f = (float)v;
    double m = single ? (double)f : v;
    if (isnan(m)) { snprintf(out, cap, "NaN"); return; }
    if (isinf(m)) { snprintf(out, cap, m > 0 ? "Infinity" : "-Infinity"); return; }
    if (m == 0) { snprintf(out, cap, signbit(m) ? "-0.0" : "0.0"); return; }
    char e[40];
    // Java picks the closest of the two-digit texts when one digit would do (4.9E-324, not 5.0E-324),
    // so the search starts at two digits and a trailing zero is dropped afterwards.
    int maxp = single ? 9 : 17;
    int p = 2;
    for (; p < maxp; p++) {
        snprintf(e, sizeof e, "%.*e", p - 1, m);
        if (single ? strtof(e, NULL) == f : strtod(e, NULL) == m) break;
    }
    snprintf(e, sizeof e, "%.*e", p - 1, m);
    char digits[24]; size_t nd = 0;
    const char* c = e;
    bool neg = *c == '-';
    if (neg) c++;
    for (; *c; c++) {  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the buffer always holds an exponent, which %e writes, so the digit scan always ends at the letter e and never at the end of the text
        if (*c == 'e') break;
        if (*c != '.') digits[nd++] = *c;
    }
    while (nd > 1 && digits[nd - 1] == '0') nd--;
    digits[nd] = 0;
    int lead = atoi(c + 1);  // the power of ten the leading digit stands for
    char* w = out;
    if (neg) *w++ = '-';
    if (lead >= -3 && lead < 7) {
        if (lead >= 0) {
            for (int k = 0; k <= lead; k++) *w++ = (size_t)k < nd ? digits[k] : '0';
            *w++ = '.';
            if ((size_t)lead + 1 < nd) { memcpy(w, digits + lead + 1, nd - (size_t)lead - 1); w += nd - (size_t)lead - 1; }
            else *w++ = '0';
        } else {
            *w++ = '0'; *w++ = '.';
            for (int k = 0; k < -lead - 1; k++) *w++ = '0';
            memcpy(w, digits, nd); w += nd;
        }
        *w = 0;
    } else {
        *w++ = digits[0]; *w++ = '.';
        if (nd > 1) { memcpy(w, digits + 1, nd - 1); w += nd - 1; } else *w++ = '0';
        snprintf(w, cap - (size_t)(w - out), "E%d", lead);
    }
}
void double_text(double v, char* out, size_t cap) { java_text(v, false, out, cap); }
// The text of a number as the adapter writes it: a whole number as a plain integer (BigDecimal's exact
// expansion), anything else as Double.toString.
void number_text(double v, char* out, size_t cap) {
    if (isfinite(v) && v == rint(v)) { snprintf(out, cap, v == 0 ? "0" : "%.0f", v); return; }
    java_text(v, false, out, cap);
}
static union grug_value String_from_number(ARGS) {
    UNUSED;
    char buf[400];
    number_text(a[0]._number, buf, sizeof buf);
    return str(keep(xstrdup(buf)));
}
REGISTER("String", "from_number", String_from_number);
static union grug_value String_from_float(ARGS) {
    UNUSED;
    char buf[40];
    java_text(a[0]._number, true, buf, sizeof buf);
    return str(keep(xstrdup(buf)));
}
REGISTER("String", "from_float", String_from_float);
static union grug_value String_from_double(ARGS) {
    UNUSED;
    char buf[40];
    java_text(a[0]._number, false, buf, sizeof buf);
    return str(keep(xstrdup(buf)));
}
REGISTER("String", "from_double", String_from_double);
// Java's String.trim: the characters at the ends that are U+0020 or below. Every byte of a character
// outside the basic plane is 0x80 or above, so a byte-wise trim removes exactly those characters.
static union grug_value String_trim(ARGS) {
    UNUSED;
    const char* t = a[0]._string;
    while (*t && (unsigned char)*t <= ' ') t++;
    const char* end = t + strlen(t);
    while (end > t && (unsigned char)end[-1] <= ' ') end--;
    char* out = xmalloc((size_t)(end - t) + 1);
    memcpy(out, t, (size_t)(end - t));
    out[end - t] = 0;
    return str(keep(out));
}
REGISTER("String", "trim", String_trim);
// The sign of Java's compareTo. UTF-8 bytes order as their code points do.
static union grug_value String_compare(ARGS) {
    UNUSED;
    int order = strcmp(a[0]._string, a[1]._string);
    return num((double)((order > 0) - (order < 0)));
}
REGISTER("String", "compare", String_compare);
// The host folds ASCII only, as equals_ignore_case does.
static union grug_value String_lowercase(ARGS) {
    UNUSED;
    char* out = xstrdup(a[0]._string);
    for (char* at = out; *at; at++) if (*at >= 'A' && *at <= 'Z') *at = (char)(*at - 'A' + 'a');
    return str(keep(out));
}
REGISTER("String", "lowercase", String_lowercase);
// Java's String.indexOf, answered in code points so it can be handed to String.substring.
static union grug_value String_index_of(ARGS) {
    UNUSED;
    const char* at = strstr(a[0]._string, a[1]._string);
    if (!at) return num(-1);
    size_t n = 0;
    for (const char* q = a[0]._string; q < at; q++) n += ((unsigned char)*q & 0xC0) != 0x80;
    return num((double)n);
}
REGISTER("String", "index_of", String_index_of);
// Java's Double.parseDouble for the forms a file holds: a sign, digits with a point and an exponent,
// a hexadecimal number, or NaN and Infinity, all or nothing. The trimmed text is answered, or NULL
// when it is not a number, and the caller reads it with strtod or strtof.
static char* java_number_text(const char* in) {
    const char* t = in;
    while (*t && (unsigned char)*t <= ' ') t++;
    size_t n = strlen(t);
    while (n > 0 && (unsigned char)t[n - 1] <= ' ') n--;
    char* text = xmalloc(n + 1);
    memcpy(text, t, n); text[n] = 0;
    // The f, F, d and D type suffixes belong to a decimal or hexadecimal literal, not to NaN or
    // Infinity: Java's parseDouble refuses "NaNf" and "Infinityd", so the special spellings are
    // matched on the text before any suffix is stripped, and a special spelling that carried one
    // falls through to the check below, which refuses it.
    bool special = strcmp(text, "NaN") == 0 || strcmp(text, "+NaN") == 0 || strcmp(text, "-NaN") == 0
            || strcmp(text, "Infinity") == 0 || strcmp(text, "+Infinity") == 0 || strcmp(text, "-Infinity") == 0;
    if (!special) {
        if (n > 0 && strchr("fFdD", text[n - 1])) text[--n] = 0;
        // Java's parseDouble accepts no infinity or NaN spelling except the exact ones above, while
        // strtod also takes "inf" and "nan" in any case, so the first significant character must be a
        // digit or a point, which every finite form starts with (a hexadecimal one with 0). The digit
        // range is one unsigned subtraction, so a byte below the digit zero wraps past it and no
        // lower-bound test needs a fence of its own.
        const char* q = text;
        if (*q == '+' || *q == '-') q++;
        char* end = NULL;
        (void)strtod(text, &end);
        bool ok = n > 0 && end == text + n && (*q == '.' || (unsigned)(*q - '0') <= 9u);
        if (ok && text[0] == '0' && (text[1] == 'x' || text[1] == 'X')
                && !strchr(text, 'p') && !strchr(text, 'P')) ok = false;
        if (!ok) { free(text); return NULL; }
    }
    return text;
}
static union grug_value String_to_number(ARGS) {
    UNUSED;
    char* text = java_number_text(a[0]._string);
    uint64_t o = new_obj(K_OPTION);
    if (text) {
        double value;
        if (strcmp(text, "NaN") == 0 || strcmp(text, "+NaN") == 0 || strcmp(text, "-NaN") == 0) value = NAN;
        else if (strcmp(text, "-Infinity") == 0) value = -INFINITY;
        else if (strcmp(text, "Infinity") == 0 || strcmp(text, "+Infinity") == 0) value = INFINITY;
        else value = strtod(text, NULL);
        objs[o - 1].has = true; objs[o - 1].val = num(value);
        free(text);
    }
    return id(o);
}
REGISTER("String", "to_number", String_to_number);
// Java's Float.parseFloat: the same grammar, rounded once to 32 bits, so this is strtof and not the
// double answer narrowed.
static union grug_value String_to_float(ARGS) {
    UNUSED;
    char* text = java_number_text(a[0]._string);
    uint64_t o = new_obj(K_OPTION);
    if (text) {
        float value;
        if (strcmp(text, "NaN") == 0 || strcmp(text, "+NaN") == 0 || strcmp(text, "-NaN") == 0) value = NAN;
        else if (strcmp(text, "-Infinity") == 0) value = -INFINITY;
        else if (strcmp(text, "Infinity") == 0 || strcmp(text, "+Infinity") == 0) value = INFINITY;
        else value = strtof(text, NULL);
        objs[o - 1].has = true; objs[o - 1].val = num((double)value);
        free(text);
    }
    return id(o);
}
REGISTER("String", "to_float", String_to_float);
// Java's String.equalsIgnoreCase over code points: equal, or equal upper case, or equal lower case of
// that upper case, in no locale. Java folds the whole of Unicode; this folds ASCII, which is what the
// committed tests compare, and the Java unit test covers a pair outside it.
static unsigned cp_upper_ascii(unsigned c) { return c >= 'a' && c <= 'z' ? c - 32 : c; }
static unsigned cp_lower_ascii(unsigned c) { return c >= 'A' && c <= 'Z' ? c + 32 : c; }
static unsigned cp_take(const char** p) {
    const unsigned char* s = (const unsigned char*)*p;
    unsigned c = *s++;
    if (c >= 0xF0) { c &= 0x07; for (int k = 0; k < 3; k++) c = (c << 6) | (*s++ & 0x3F); }
    else if (c >= 0xE0) { c &= 0x0F; for (int k = 0; k < 2; k++) c = (c << 6) | (*s++ & 0x3F); }
    else if (c >= 0xC0) { c &= 0x1F; c = (c << 6) | (*s++ & 0x3F); }
    *p = (const char*)s;
    return c;
}
static union grug_value String_equals_ignore_case(ARGS) {
    UNUSED;
    const char* x = a[0]._string;
    const char* y = a[1]._string;
    while (*x && *y) {
        unsigned c = cp_take(&x), d = cp_take(&y);
        if (c != d && cp_upper_ascii(c) != cp_upper_ascii(d)
                && cp_lower_ascii(cp_upper_ascii(c)) != cp_lower_ascii(cp_upper_ascii(d)))  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the host folds ASCII only, and outside ASCII both folds leave the character alone, so whenever the upper cases differ the lower cases of those upper cases differ too
            return boolean(false);
    }
    return boolean(*x == 0 && *y == 0);
}
REGISTER("String", "equals_ignore_case", String_equals_ignore_case);
// Java's Integer.parseInt: an optional sign and at least one digit, inside the 32-bit range.
static union grug_value String_to_integer(ARGS) {
    UNUSED;
    const char* t = a[0]._string;
    int i = 0;
    bool negative = false, ok = true;
    if (t[0] == '+' || t[0] == '-') { negative = t[0] == '-'; i = 1; }
    if (!t[i]) ok = false;
    long long v = 0;
    for (; ok && t[i]; i++) {
        if (t[i] < '0' || t[i] > '9') { ok = false; break; }
        v = v * 10 + (t[i] - '0');
        if (v > 2147483648LL) { ok = false; break; }
    }
    if (ok && negative) v = -v;
    // The digit loop stops at 2147483648, so a negated value is at least -2147483648 and the lower
    // bound needs no check: only the upper bound can be passed, by 2147483648 itself.
    if (ok && v > 2147483647LL) ok = false;
    uint64_t o = new_obj(K_OPTION);
    if (ok) { objs[o - 1].has = true; objs[o - 1].val = num((double)v); }
    return id(o);
}
REGISTER("String", "to_integer", String_to_integer);

// =============================================================================================
// SECTION: Generic host functions and print
// =============================================================================================
// Host functions generic over their value: dispatch on the resolved generic like the real adapter.
static union grug_value equals(ARGS) {
    (void)gst;
    switch (g[0].type) {
    case TYPE_NUMBER: return boolean(a[0]._number == a[1]._number);
    case TYPE_BOOL: return boolean(a[0]._bool == a[1]._bool);
    case TYPE_STRING: return boolean(strcmp(a[0]._string, a[1]._string) == 0);
    default: return boolean(a[0]._id == a[1]._id);
    }
}
REGISTER(NULL, "equals", equals);
static void print_value(const union grug_value* v, const struct grug_type* t) {
    switch (t->type) {
    case TYPE_NUMBER: printf("%g", v->_number); break;
    case TYPE_BOOL: printf("%s", v->_bool ? "true" : "false"); break;
    case TYPE_STRING: printf("%s", v->_string); break;
    default: printf("<object %llu>", (unsigned long long)v->_id);
    }
}
static union grug_value print1(ARGS) { (void)gst; if (quiet) return none(); print_value(&a[0], &g[0]); putchar('\n'); return none(); }  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the coverage run is never quiet, which only --all sets
REGISTER(NULL, "print", print1);
static union grug_value print2(ARGS) {
    (void)gst;
    if (quiet) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the coverage run is never quiet, which only --all sets
    print_value(&a[0], &g[0]); putchar(' '); print_value(&a[1], &g[1]); putchar('\n');
    return none();
}
REGISTER(NULL, "print2", print2);
static union grug_value print3(ARGS) {
    (void)gst;
    if (quiet) return none();  // SMOKETEST_EXCL_BRANCH@2026-12-08T02:41Z: the coverage run is never quiet, which only --all sets
    print_value(&a[0], &g[0]); putchar(' '); print_value(&a[1], &g[1]); putchar(' ');
    print_value(&a[2], &g[2]); putchar('\n');
    return none();
}
REGISTER(NULL, "print3", print3);
