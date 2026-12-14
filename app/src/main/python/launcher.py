"""Entry point called from the Android service (Java) via Chaquopy.

Runs the upstream tg-ws-proxy core headless inside the app's :proxy process.
"""
import os
import sys


def run(args, workdir):
    os.chdir(workdir)
    sys.argv = ["tg-ws-proxy"] + list(args)
    from proxy.tg_ws_proxy import main
    main()
