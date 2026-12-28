#!/bin/sh
# Baut die Demo: braucht gcc-mipsel-linux-gnu (apt) und python3
set -e
cd "$(dirname "$0")"
P=mipsel-linux-gnu-
${P}gcc -march=r3000 -mabi=32 -mfp32 -msoft-float -mno-abicalls -fno-pic -G0 -Os -ffreestanding -fno-builtin -fno-tree-loop-distribute-patterns -fno-stack-protector -nostdlib -static -Wl,-T,ps1.ld -Wl,--build-id=none -o /tmp/foxdemo.elf start.S main.c -lgcc
${P}objcopy -O binary /tmp/foxdemo.elf /tmp/foxdemo.bin
python3 - <<'P'
import struct
d=open('/tmp/foxdemo.bin','rb').read(); d+=b'\0'*(-len(d)%2048)
h=bytearray(2048); h[0:8]=b'PS-X EXE'
struct.pack_into('<IIII',h,0x10,0x80010000,0,0x80010000,len(d)); struct.pack_into('<II',h,0x30,0x801fff00,0)
h[0x4c:0x4c+23]=b'Fox Demo by Mr.Fox (EU)'
open('FoxDemo.exe','wb').write(bytes(h)+d); print('FoxDemo.exe',len(h)+len(d))
P
