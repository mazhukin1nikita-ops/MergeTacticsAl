cd /home/claude/w/hog; export LC_ALL=C.UTF-8; java -Xmx1200m -Dstdout.encoding=UTF-8 -cp ../s/${CL:-hg}:/tmp/jc:/opt/gradle/lib/kotlin-stdlib-2.0.21.jar H "$@" 2>&1 | grep -v Picked
