#ifndef TIMER_PROBE_H
#define TIMER_PROBE_H

#include <errno.h>
#include <poll.h>
#include <stddef.h>
#include <unistd.h>

#define CHILD_FD_GO 3
#define CHILD_FD_REPORT 4

enum child_wake_byte
{
    CHILD_WAKE_PROBE = 'Q',
    CHILD_WAKE_RUN = 'A',
    CHILD_WAKE_SAFEMODE = 'S',
    CHILD_HEARTBEAT = 'H',
};

#define CHILD_PROBE 0x50524f42
#define CHILD_PROBE_TIMEOUT_MS 30000
#define FAKE_FIELD_PLANT_BUDGET 4

struct child_probe
{
    int magic;
    int uid, euid;
};

enum probe_field
{
    PROBE_FIELD_UID,
    PROBE_FIELD_EUID
};

enum probe_plant_result
{
    PROBE_PLANT_OK,
    PROBE_PLANT_RETRY,
    PROBE_PLANT_FAIL
};

typedef enum probe_plant_result (*probe_plant_fn)(unsigned long long target,
                                                  const char *what, int attempt,
                                                  unsigned char *raw);

long now_ms(void);
void log_msg(const char *fmt, ...);

int probe_child(int go_fd, int st_fd, int *uid, int *euid);
int fix_fake_field(int go_fd, int st_fd, unsigned long long target,
                   enum probe_field field, const char *what, unsigned char *raw,
                   probe_plant_fn plant);

#endif
