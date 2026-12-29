ENTRY(_start)
SECTIONS{ . = 0x80010000; .text : { *(.start) *(.text*) *(.rodata*) *(.data*) *(.sdata*) }
. = ALIGN(4); __bss_start = .; .bss : { *(.sbss*) *(.bss*) *(COMMON) } . = ALIGN(4); __bss_end = .;
/DISCARD/ : { *(.reginfo) *(.MIPS*) *(.comment) *(.pdr) *(.gnu*) *(.note*) } }
