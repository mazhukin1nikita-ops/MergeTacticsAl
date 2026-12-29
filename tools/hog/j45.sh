cd /home/claude/w/s; export LC_ALL=C.UTF-8; java ${JO:-} -Xmx2500m -Dstdout.encoding=UTF-8 -cp ${CL:-hj}:/tmp/jc:/tmp/ort.jar:/opt/gradle/lib/kotlin-stdlib-2.0.21.jar J45 "$@" 2>&1 | grep -v Picked
