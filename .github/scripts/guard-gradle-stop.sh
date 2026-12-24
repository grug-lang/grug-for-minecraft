# Sourced by every tracked gradlew. `gradlew --stop` stops every daemon of its Gradle version for
# the whole user, including one that is running another session's build (#3202), and no settings or
# init script runs for it, so the wrapper script is the only place in the repository that can refuse.
# A busy daemon is asked for rather than a lock, so a build that took no lock is protected too.
# CI has one build per machine and is left alone.

grug_refuse_busy_stop() {
    grug_stopping=
    for grug_arg do
        shift
        case $grug_arg in
            --stop) grug_stopping=1 grug_arg=--status ;;
            -q | --quiet) continue ;; # would hide the table
        esac
        set -- "$@" "$grug_arg"
    done
    [ -n "$grug_stopping" ] && [ "${CI:-}" != true ] || return 0

    grug_status=$("$0" "$@") || die "gradlew --stop refused: 'gradlew --status' failed"
    grug_busy=$(printf '%s\n' "$grug_status" | awk '$2 == "BUSY" { print $1 }' | tr '\n' ' ')
    [ -z "$grug_busy" ] || die "gradlew --stop refused: Gradle daemon(s) ${grug_busy}are running a \
build, perhaps another session's, and --stop would kill it (#3202). Stop after it finishes."
}

grug_refuse_busy_stop "$@"
