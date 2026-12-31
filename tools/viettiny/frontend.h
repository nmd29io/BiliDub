#ifndef BILIDUB_VIETTINY_FRONTEND_H
#define BILIDUB_VIETTINY_FRONTEND_H
#include <stddef.h>
typedef struct VietTinyFrontend VietTinyFrontend;
/* One serial owner. Input is UTF-8 and never evaluated as JavaScript. */
VietTinyFrontend *vt_open(const char *source,size_t source_len,const char *lexicon,size_t lexicon_len,
                         const char *ort_path,const char *letters_path);
char *vt_read(VietTinyFrontend *vt,const char *text,size_t len,size_t *out_len);
void vt_close(VietTinyFrontend *vt);
#endif
