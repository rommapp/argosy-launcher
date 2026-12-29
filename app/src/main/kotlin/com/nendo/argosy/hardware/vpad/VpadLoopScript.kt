package com.nendo.argosy.hardware.vpad

import com.nendo.argosy.util.RootShell

/**
 * The root parent loop (watchdog layer 4) that runs [VpadFiles.DAEMON_CLASS] and restarts it. It
 * claims the device-wide owner file, kills a daemon that misses its heartbeat for three seconds,
 * stops after three counted exits within a minute, and exits once its package is uninstalled. A
 * restart onto an updated APK counts when the daemon ran for less than [QUICK_RESTART_SECONDS], and
 * one for another mode never does. Exits are kept as uptimes, so those later than now are from
 * before a reboot and don't count.
 */
object VpadLoopScript {
    const val FIRST_BEAT_SECONDS = 10
    const val BEAT_TIMEOUT_SECONDS = 3
    const val PACKAGE_CHECK_BEATS = 10
    const val BREAKER_WINDOW_SECONDS = 60
    const val QUICK_RESTART_SECONDS = 5
    const val UPTIME = "/proc/uptime"

    fun render(vpadDir: String, packageName: String, uid: Int, dataDir: String, mutedFile: String): String = """
        |DIR=${RootShell.quote(vpadDir)}
        |PKG=${RootShell.quote(packageName)}
        |APPUID=$uid
        |DATA=${RootShell.quote(dataDir)}
        |MUTED=${RootShell.quote(mutedFile)}
        |OWNER=${VpadFiles.OWNER}
        |state() { echo "${'$'}1" > "${'$'}DIR/${VpadFiles.LOOP_STATE}.tmp"; chmod 644 "${'$'}DIR/${VpadFiles.LOOP_STATE}.tmp"; mv "${'$'}DIR/${VpadFiles.LOOP_STATE}.tmp" "${'$'}DIR/${VpadFiles.LOOP_STATE}"; }
        |mkdir -p ${VpadFiles.OWNER_DIR}
        |if [ -f "${'$'}OWNER" ]; then
        |  read opkg ouid opid < "${'$'}OWNER"
        |  if [ -n "${'$'}opid" ] && [ "${'$'}opid" != "$$" ] && kill -0 "${'$'}opid" 2>/dev/null && grep -q "${VpadFiles.DIR}/${VpadFiles.LOOP_SCRIPT}" "/proc/${'$'}opid/cmdline" 2>/dev/null; then
        |    if [ "${'$'}opkg" != "${'$'}PKG" ]; then state "${VpadState.OWNED_BY_OTHER_BUILD} ${'$'}opkg"; fi
        |    exit 0
        |  fi
        |fi
        |echo "${'$'}PKG ${'$'}APPUID $$" > "${'$'}OWNER"
        |chmod 644 "${'$'}OWNER"
        |echo -1000 > /proc/$$/oom_score_adj
        |${noWakeConfig()}
        |: > "${'$'}DIR/${VpadFiles.DAEMON_LOG}"
        |chmod 644 "${'$'}DIR/${VpadFiles.DAEMON_LOG}"
        |release() { read opkg ouid opid < "${'$'}OWNER"; [ "${'$'}opid" = "$$" ] && rm -f "${'$'}OWNER"; }
        |while :; do
        |  if [ ! -d "${'$'}DATA" ]; then state ${VpadState.PACKAGE_GONE}; release; exit 0; fi
        |  . "${'$'}DIR/${VpadFiles.LAUNCH_ENV}"
        |  if [ ! -f "${'$'}APK" ] || [ ! -f "${'$'}LIB" ]; then state ${VpadState.STALE_APK}; sleep 5; continue; fi
        |  rm -f "${'$'}DIR/${VpadFiles.HEARTBEAT}"
        |  mkfifo "${'$'}DIR/${VpadFiles.HEARTBEAT}"
        |  exec 3<>"${'$'}DIR/${VpadFiles.HEARTBEAT}"
        |  began=${'$'}(cut -d. -f1 $UPTIME)
        |  "${'$'}{APP_PROCESS:-app_process}" -Djava.class.path="${'$'}APK" /system/bin ${VpadFiles.DAEMON_CLASS} "${'$'}DIR" "${'$'}LIB" "${'$'}DIR/${VpadFiles.HEARTBEAT}" >> "${'$'}DIR/${VpadFiles.DAEMON_LOG}" 2>&1 < /dev/null 3<&- &
        |  pid=${'$'}!
        |  state ${VpadState.RUNNING}
        |  wait_s=$FIRST_BEAT_SECONDS
        |  beats=0
        |  while kill -0 ${'$'}pid 2>/dev/null; do
        |    if ! read -r -t ${'$'}wait_s beat <&3; then echo "loop: no heartbeat, killing ${'$'}pid" >> "${'$'}DIR/${VpadFiles.DAEMON_LOG}"; kill -9 ${'$'}pid; break; fi
        |    wait_s=$BEAT_TIMEOUT_SECONDS
        |    beats=${'$'}((beats + 1))
        |    if [ ${'$'}((beats % $PACKAGE_CHECK_BEATS)) -eq 0 ] && [ ! -d "${'$'}DATA" ]; then kill -9 ${'$'}pid; wait ${'$'}pid; state ${VpadState.PACKAGE_GONE}; release; exit 0; fi
        |  done
        |  wait ${'$'}pid
        |  rc=${'$'}?
        |  exec 3<&-
        |  [ -f "${'$'}MUTED" ] && : > "${'$'}MUTED"
        |  echo "loop: daemon exited rc=${'$'}rc" >> "${'$'}DIR/${VpadFiles.DAEMON_LOG}"
        |  case ${'$'}rc in
        |    ${VpadFiles.EXIT_STOPPED}) state ${VpadState.STOPPED}; release; exit 0 ;;
        |    ${VpadFiles.EXIT_SUSPENDED}) state ${VpadState.SUSPENDED}; release; exit 0 ;;
        |  esac
        |  now=${'$'}(cut -d. -f1 $UPTIME)
        |  if [ ${'$'}rc -eq ${VpadFiles.EXIT_RESTART} ]; then continue; fi
        |  if [ ${'$'}rc -eq ${VpadFiles.EXIT_UPDATED} ] && [ ${'$'}((now - began)) -ge $QUICK_RESTART_SECONDS ]; then continue; fi
        |  recent=""
        |  [ -f "${'$'}DIR/${VpadFiles.BREAKER}" ] && for t in ${'$'}(cat "${'$'}DIR/${VpadFiles.BREAKER}"); do [ ${'$'}t -le ${'$'}now ] && [ ${'$'}((now - t)) -lt $BREAKER_WINDOW_SECONDS ] && recent="${'$'}recent ${'$'}t"; done
        |  recent="${'$'}recent ${'$'}now"
        |  echo ${'$'}recent > "${'$'}DIR/${VpadFiles.BREAKER}"
        |  chmod 644 "${'$'}DIR/${VpadFiles.BREAKER}"
        |  if [ ${'$'}(echo ${'$'}recent | wc -w) -ge 3 ]; then state ${VpadState.FAILED}; release; exit 0; fi
        |done
        |""".trimMargin()

    /**
     * One shell line that writes an input device config per Argosy pad and key device telling
     * Android their presses never wake the screen, creating the system idc folder when absent.
     */
    fun noWakeConfig(): String {
        val dir = VpadFiles.IDC_DIR
        val parent = VpadFiles.IDC_PARENT
        val files = VirtualPadLayout.productIds()
            .joinToString(" ") { "$dir/${VpadFiles.idcFileName(VirtualPadLayout.VENDOR_ID, it)}" }
        val line = RootShell.quote(VpadFiles.IDC_NO_WAKE)
        return "[ -d $dir ] || { mkdir -p $dir && chown system:system $parent $dir && chmod 755 $parent $dir && restorecon $parent $dir; }; " +
            "for f in $files; do [ \"${'$'}(cat \"${'$'}f\" 2>/dev/null)\" = $line ] || " +
            "{ echo $line > \"${'$'}f\"; chown system:system \"${'$'}f\"; chmod 644 \"${'$'}f\"; restorecon \"${'$'}f\"; }; done"
    }

    fun startCommand(scriptPath: String): String =
        "setsid nohup sh ${RootShell.quote(scriptPath)} > /dev/null 2>&1 < /dev/null &"

    /**
     * Stops the loop this package owns; the daemon exits on the broken heartbeat pipe.
     */
    fun stopCommand(vpadDir: String, packageName: String): String =
        "[ -f ${VpadFiles.OWNER} ] || exit 0\n" +
            "read opkg ouid opid < ${VpadFiles.OWNER}\n" +
            "[ \"\$opkg\" = ${RootShell.quote(packageName)} ] || exit 0\n" +
            "kill \$opid\nrm -f ${VpadFiles.OWNER}\n" +
            "echo ${VpadState.STOPPED} > ${RootShell.quote("$vpadDir/${VpadFiles.LOOP_STATE}")}\nexit 0"
}
