"""Launch the local companion with a temporary room-link handoff."""

import secrets

import Start_Sunday_Room as app


def main():
    app.TOKEN = secrets.token_hex(16)
    app.main()


if __name__ == '__main__':
    main()
