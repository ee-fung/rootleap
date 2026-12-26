
#ifndef TARGET_H
#define TARGET_H

#define STATIC_TIMER_SITE   0xffffffc0081a14d0ULL
#define TIMER_BUILD_TAG "timer-native-2.8"
#define TIMER_PROFILE   "6.1.124"

#define TIMER_SITE_LOW21    0x1a14d0ULL
#define TIMER_ALLOC         0x108ULL

#define CRED_REQ            0xb8ULL
#define CRED_ALLOC          0xc0ULL

#define SELINUX_STATE_STATIC  0xffffffc00a515250ULL
#define CRED_UID_OFF          0x4ULL

#define OFF_TASK_CRED       0x838ULL
#define COPY_PROCESS_LOW21  0xad6e8ULL
#define TASK_ALLOC_BYTES    0x1500ULL
/* 6.1 sizes task_struct_cachep from arch_task_struct_size, which vendors
 * extend; accept the observed BTF size and the usual SLUB roundups. */
#define TASK_ALLOC_MAX      0x1780ULL
#define FULLCAP             0x1ffffffffffULL

#define ROOT_USER_STATIC    0xffffffc00a1b1148ULL
#define INIT_USER_NS_STATIC 0xffffffc00a1b0eb0ULL
#define INIT_UCOUNTS_STATIC 0xffffffc00a1b29f8ULL
#define INIT_GROUPS_STATIC  0xffffffc00a1b2468ULL
/* SELinux cred blob offset: 0 when it is the only cred blob, 8 when
 * landlock precedes it.  6.1 places it at 0. */
#define SELINUX_CRED_OFF    0x0U
#define SELINUX_SID_KERNEL  1U

#define VR_TAG_A_OFF        0x06ULL
#define VR_TAG_B_OFF        0x2cULL

#define TP_SYS_EXIT_STATIC   0xffffffc00a3892c0ULL
#define TRACEPOINT_FUNCS_OFF 0x40ULL

#endif
