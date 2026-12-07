"""Boshqaruv buyruqlari.

    python -m app.cli create-device "Telefonim"   # yangi qurilma tokeni (bir marta ko'rsatiladi)
    python -m app.cli pair                        # telefonni ulash uchun 6 xonali kod (10 daqiqa)
    python -m app.cli list-devices
    python -m app.cli revoke-device 3
"""
import sys

from sqlalchemy import select

from app.config import load_settings
from app.db import AuditLog, Device, make_session_factory
from app.security import create_device, create_pairing_code


def main(argv: list[str]) -> int:
    if not argv:
        print(__doc__)
        return 1
    sessions = make_session_factory(load_settings().database_url)
    with sessions() as db:
        cmd = argv[0]
        if cmd == "create-device" and len(argv) == 2:
            token = create_device(db, argv[1])
            print("Qurilma yaratildi. Tokenni ilovaga kiriting (u qayta ko'rsatilmaydi):")
            print(token)
            return 0
        if cmd == "pair":
            code = create_pairing_code(db)
            print("=" * 44)
            print(f"  TELEFONNI ULASH KODI:  {code[:3]} {code[3:]}")
            print("  Ilova > Sozlamalar > AI server > Ulanish kodi")
            print("  Kod 10 daqiqa amal qiladi.")
            print("=" * 44)
            return 0
        if cmd == "list-devices":
            for d in db.scalars(select(Device)):
                print(f"{d.id}\t{d.name}\t{'bekor' if d.revoked else 'faol'}\t{d.created_at:%Y-%m-%d}")
            return 0
        if cmd == "revoke-device" and len(argv) == 2:
            d = db.get(Device, int(argv[1]))
            if d is None:
                print("Topilmadi")
                return 1
            d.revoked = True
            db.add(AuditLog(device_id=d.id, action="device.revoke"))
            db.commit()
            print(f"{d.name} bekor qilindi")
            return 0
    print(__doc__)
    return 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
