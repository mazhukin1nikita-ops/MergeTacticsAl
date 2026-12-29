cd /home/claude/w/s; export LC_ALL=C.UTF-8; exec java ${JO:-} -Xmx2000m -Dstdout.encoding=UTF-8 -cp ${CL:-ht}:/tmp/jc:/tmp/ort.jar:/opt/gradle/lib/kotlin-stdlib-2.0.21.jar Tune "$@"
