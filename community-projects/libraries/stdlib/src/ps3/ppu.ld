OUTPUT_FORMAT("elf64-powerpc")
ENTRY(_start)

PHDRS
{
	text PT_LOAD FILEHDR PHDRS FLAGS(5);
	data PT_LOAD FLAGS(6);
	process 0x60000001 FLAGS(0);
	prx 0x60000002 FLAGS(0);
}

SECTIONS
{
	. = 0x10000 + SIZEOF_HEADERS;
	.text : { *(.text .text.*) } :text
	.rodata : { *(.rodata .rodata.*) } :text
	.sys_proc_param : { *(.sys_proc_param) } :text :process
	.sys_proc_prx_param : { *(.sys_proc_prx_param) } :text :prx

	. = ALIGN(64K);
	.data : { *(.data .data.*) } :data
	.bss : { *(.bss .bss.* COMMON) } :data
	. = ALIGN(1M);
	.io (NOLOAD) : { ioBuffer = .; . += 2M; } :data
}
