/* QNX process entry for the freestanding build. This client has no CRT constructors. */
.text
.global _start
.type _start, %function
_start:
    mov x4, x0
    ldr w19, [sp]
    add x20, sp, #8
    add x21, x20, x19, lsl #3
    add x21, x21, #8

    /* _init_libc(argc, argv, envp, auxv, loader argument). */
    mov x3, x21
1:
    ldr x8, [x3], #8
    cbnz x8, 1b
    mov w0, w19
    mov x1, x20
    mov x2, x21
    bl _init_libc
    bl __get_errno_ptr
    str wzr, [x0]

    mov w0, w19
    mov x1, x20
    mov x2, x21
    bl main
    bl exit
    brk #0
.size _start, . - _start
.section .note.GNU-stack,"",%progbits
