/*
 * Host test for the child credential probe protocol and the fake-cred
 * repair loop.  No device, kernel or timer is touched: the child side is a
 * pipe prefilled with replies, and the plant is a scripted callback.
 */
#include <errno.h>
#include <fcntl.h>
#include <stdio.h>
#include <string.h>

#include "timer_probe.h"

static int g_checks;
static int g_failures;
static long g_now;

static long now_ms(void)
{
    g_now += 10000;
    return g_now;
}

static void logf(const char *fmt, ...)
{
    (void)fmt;
}

static void check(int cond, const char *file, int line, const char *what)
{
    g_checks++;
    if (!cond)
    {
        fprintf(stderr, "FAIL %s:%d: %s\n", file, line, what);
        g_failures++;
    }
}

#define CHECK(cond) check((cond), __FILE__, __LINE__, #cond)

static enum probe_plant_result g_results[8];
static int g_calls;

static enum probe_plant_result scripted_plant(unsigned long long target,
                                              const char *what, int attempt,
                                              unsigned char *raw)
{
    int i = g_calls++;

    (void)target;
    (void)what;
    (void)attempt;
    (void)raw;
    return g_results[i < 8 ? i : 7];
}

static void set_results(int n, enum probe_plant_result r)
{
    (void)n;
    for (int i = 0; i < 8; i++)
        g_results[i] = r;
    g_calls = 0;
}

static void make_pipes(int go[2], int st[2])
{
    CHECK(pipe(go) == 0);
    CHECK(pipe(st) == 0);
}

static void close_pipes(int go[2], int st[2])
{
    close(go[0]);
    close(go[1]);
    close(st[0]);
    close(st[1]);
}

static void queue_probe(int st_w, int uid, int euid)
{
    struct child_probe q = {CHILD_PROBE, uid, euid};

    CHECK(write(st_w, &q, sizeof(q)) == (ssize_t)sizeof(q));
}

static int count_go_bytes(int go_r)
{
    char buf[16];
    ssize_t n = read(go_r, buf, sizeof(buf));

    if (n < 0 && (errno == EAGAIN || errno == EWOULDBLOCK))
        return 0;
    return (int)n;
}

static void test_probe_happy_path(void)
{
    int go[2], st[2], uid = -1, euid = -1;
    char ch;

    make_pipes(go, st);
    queue_probe(st[1], 7, -119);
    CHECK(probe_child(go[1], st[0], &uid, &euid) == 0);
    CHECK(uid == 7);
    CHECK(euid == -119);
    CHECK(read(go[0], &ch, 1) == 1 && ch == 'Q');
    close_pipes(go, st);
}

static void test_probe_bad_magic(void)
{
    int go[2], st[2], uid = -1, euid = -1;
    struct child_probe q = {0, 0, 0};

    make_pipes(go, st);
    CHECK(write(st[1], &q, sizeof(q)) == (ssize_t)sizeof(q));
    CHECK(probe_child(go[1], st[0], &uid, &euid) == -1);
    close_pipes(go, st);
}

static void test_probe_eof(void)
{
    int go[2], st[2], uid = -1, euid = -1;

    make_pipes(go, st);
    close(st[1]);
    CHECK(probe_child(go[1], st[0], &uid, &euid) == -1);
    close(go[0]);
    close(go[1]);
    close(st[0]);
}

static void test_probe_timeout(void)
{
    int go[2], st[2], uid = -1, euid = -1;

    make_pipes(go, st);
    g_now = 0;
    CHECK(probe_child(go[1], st[0], &uid, &euid) == -1);
    close_pipes(go, st);
}

static void test_fix_uid_retries_until_zero(void)
{
    int go[2], st[2];

    make_pipes(go, st);
    CHECK(fcntl(go[0], F_SETFL, O_NONBLOCK) == 0);
    set_results(2, PROBE_PLANT_OK);
    queue_probe(st[1], -118, 0);
    queue_probe(st[1], 0, 0);
    CHECK(fix_fake_field(go[1], st[0], 0, 0, "fake_uid", NULL,
                         scripted_plant) == 0);
    CHECK(g_calls == 2);
    CHECK(count_go_bytes(go[0]) == 2);
    close_pipes(go, st);
}

static void test_fix_euid_retries_until_zero(void)
{
    int go[2], st[2];

    make_pipes(go, st);
    set_results(2, PROBE_PLANT_OK);
    queue_probe(st[1], 0, -119);
    queue_probe(st[1], 0, 0);
    CHECK(fix_fake_field(go[1], st[0], 0, 1, "fake_euid", NULL,
                         scripted_plant) == 0);
    CHECK(g_calls == 2);
    close_pipes(go, st);
}

static void test_fix_field_caps_silent_misses_at_four_plants(void)
{
    int go[2], st[2];

    make_pipes(go, st);
    CHECK(fcntl(go[0], F_SETFL, O_NONBLOCK) == 0);
    set_results(4, PROBE_PLANT_OK);
    for (int i = 0; i < 4; i++)
        queue_probe(st[1], -118, 0);
    CHECK(fix_fake_field(go[1], st[0], 0, 0, "fake_uid", NULL,
                         scripted_plant) == -1);
    CHECK(g_calls == 4);
    CHECK(count_go_bytes(go[0]) == 4);
    close_pipes(go, st);
}

static void test_fix_field_counts_retryable_failures_in_budget(void)
{
    int go[2], st[2];

    make_pipes(go, st);
    set_results(4, PROBE_PLANT_RETRY);
    CHECK(fix_fake_field(go[1], st[0], 0, 0, "fake_uid", NULL,
                         scripted_plant) == -1);
    CHECK(g_calls == 4);
    close_pipes(go, st);
}

static void test_fix_field_shares_budget_between_miss_and_retry(void)
{
    int go[2], st[2];

    make_pipes(go, st);
    set_results(0, PROBE_PLANT_OK);
    g_results[0] = PROBE_PLANT_RETRY;
    g_results[1] = PROBE_PLANT_OK;
    g_results[2] = PROBE_PLANT_OK;
    queue_probe(st[1], -118, 0);
    queue_probe(st[1], 0, 0);
    CHECK(fix_fake_field(go[1], st[0], 0, 0, "fake_uid", NULL,
                         scripted_plant) == 0);
    CHECK(g_calls == 3);
    close_pipes(go, st);
}

static void test_fix_field_stops_on_non_retryable_failure(void)
{
    int go[2], st[2];

    make_pipes(go, st);
    set_results(4, PROBE_PLANT_FAIL);
    CHECK(fix_fake_field(go[1], st[0], 0, 0, "fake_uid", NULL,
                         scripted_plant) == -1);
    CHECK(g_calls == 1);
    close_pipes(go, st);
}

static void test_fix_field_probe_failure_stops(void)
{
    int go[2], st[2];

    make_pipes(go, st);
    close(st[1]);
    set_results(4, PROBE_PLANT_OK);
    CHECK(fix_fake_field(go[1], st[0], 0, 0, "fake_uid", NULL,
                         scripted_plant) == -1);
    CHECK(g_calls == 1);
    close(go[0]);
    close(go[1]);
    close(st[0]);
}

int main(void)
{
    test_probe_happy_path();
    test_probe_bad_magic();
    test_probe_eof();
    test_probe_timeout();
    test_fix_uid_retries_until_zero();
    test_fix_euid_retries_until_zero();
    test_fix_field_caps_silent_misses_at_four_plants();
    test_fix_field_counts_retryable_failures_in_budget();
    test_fix_field_shares_budget_between_miss_and_retry();
    test_fix_field_stops_on_non_retryable_failure();
    test_fix_field_probe_failure_stops();

    printf("timer_probe_test: %d checks, %d failures\n", g_checks,
           g_failures);
    return g_failures ? 1 : 0;
}
