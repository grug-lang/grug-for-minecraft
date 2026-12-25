# Sourced by every tracked gradlew. `gradlew --stop` stops every daemon of its Gradle version for
# the whole user, including one that is running another session's build (#3202), and no settings or
# init script runs for it, so the wrapper script is the only place in the repository that can refuse.
# The daemons are asked rather than a lock, so a build that took no lock is protected too.
# CI has one build per machine and is left alone.

grug_refuse_busy_stop() {
    grug_stopping=
    for grug_arg do
        shift
        case $grug_arg in
            --stop | -stop) grug_stopping=1 grug_arg=--status ;;
        esac
        set -- "$@" "$grug_arg"
    done
    [ -n "$grug_stopping" ] && [ "${CI:-}" != true ] || return 0

    # Not "$0": under `sh gradlew` it is a bare name that would be looked up in PATH.
    grug_status=$(sh "$APP_HOME/gradlew" "$@") ||
        die "gradlew --stop refused: 'gradlew --status' failed"
    # Only an idle or a stopped daemon surely runs no build; a canceled or stop-requested one may.
    grug_busy=$(printf '%s\n' "$grug_status" |
        awk '$1 ~ /^[0-9]+$/ && $2 != "IDLE" && $2 != "STOPPED" { print $1 }' | tr '\n' ' ')
    [ -z "$grug_busy" ] || die "gradlew --stop refused: Gradle daemon(s) ${grug_busy}may be running a \
build, perhaps another session's, and --stop would kill it (#3202). Stop after it finishes."
}

grug_refuse_busy_stop "$@"
