#!/usr/local/bin/python2

import sys
from addrgen import addr_from_mpk

mpk = sys.argv[1]
chain = sys.argv[2]
num = sys.argv[3]

for i in range(int(num)):
	print addr_from_mpk(mpk, i,chain)

