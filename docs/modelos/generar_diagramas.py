"""Rebuild repository diagrams: python generar_diagramas.py (reportlab, pypdfium2)."""
from pathlib import Path
import re
import shutil

from reportlab.pdfgen import canvas
from reportlab.lib.colors import HexColor, Color, white
from reportlab.pdfbase.pdfmetrics import stringWidth
import pypdfium2 as pdfium

ROOT = Path(__file__).resolve().parents[2]
OUT = Path(__file__).resolve().parent
W, H = 1600, 1100
NAVY = HexColor('#14324b')
BLUE = HexColor('#0969a8')
TEAL = HexColor('#146c60')
GRAY = HexColor('#526575')


def page(path, title, subtitle):
    c = canvas.Canvas(str(path), pagesize=(W, H))
    c.setTitle(title)
    c.setAuthor('CineConecta - SID II')
    c.setFillColor(HexColor('#f5f8fb'))
    c.rect(0, 0, W, H, fill=1, stroke=0)
    c.setFillColor(NAVY)
    c.setFont('Helvetica-Bold', 26)
    c.drawString(40, 1055, title)
    c.setFont('Helvetica', 12)
    c.setFillColor(GRAY)
    c.drawString(40, 1027, subtitle)
    return c


def box(c, x, top, width, title, rows, notes=(), color=NAVY, leading=23):
    height = 47 + len(rows) * leading + (len(notes) * 17 + 12 if notes else 10)
    bottom = top - height
    c.setFillColor(white)
    c.setStrokeColor(HexColor('#c7d5df'))
    c.roundRect(x, bottom, width, height, 8, fill=1, stroke=1)
    c.setFillColor(color)
    c.rect(x, top - 36, width, 36, fill=1, stroke=0)
    c.setFillColor(white)
    c.setFont('Helvetica-Bold', 14)
    c.drawString(x + 14, top - 24, title)
    for i, row in enumerate(rows):
        y = top - 58 - i * leading
        highlight = any(key in row for key in ('lastEventSeq', 'open :', 'Snapshot'))
        if highlight:
            c.setFillColor(HexColor('#edf5ff'))
            c.rect(x + 5, y - 5, width - 10, leading, fill=1, stroke=0)
        c.setFillColor(BLUE if highlight else NAVY)
        size = 11
        while stringWidth(row, 'Courier', size) > width - 28:
            size -= .25
        c.setFont('Courier', size)
        c.drawString(x + 14, y, row)
    y = top - 58 - len(rows) * leading - 4
    c.setFillColor(GRAY)
    c.setFont('Helvetica', 10.5)
    for note in notes:
        c.drawString(x + 14, y, note)
        y -= 17
    return bottom


def connector(c, points, label, label_at, dashed=False):
    c.setStrokeColor(BLUE)
    c.setFillColor(BLUE)
    c.setLineWidth(1.5)
    c.setDash(5, 4) if dashed else c.setDash()
    p = c.beginPath()
    p.moveTo(*points[0])
    for pt in points[1:]:
        p.lineTo(*pt)
    c.drawPath(p)
    c.setDash()
    a, b = points[-2:]
    dx, dy = b[0] - a[0], b[1] - a[1]
    length = (dx * dx + dy * dy) ** .5
    ux, uy = dx / length, dy / length
    head = c.beginPath()
    head.moveTo(*b)
    head.lineTo(b[0] - 9 * ux + 4 * uy, b[1] - 9 * uy - 4 * ux)
    head.lineTo(b[0] - 9 * ux - 4 * uy, b[1] - 9 * uy + 4 * ux)
    head.close()
    c.drawPath(head, fill=1, stroke=0)
    c.setFont('Helvetica-Bold', 10)
    c.drawString(*label_at, label)


def finish(c, source):
    c.setFont('Helvetica', 10)
    c.setFillColor(GRAY)
    c.drawString(40, 38, source)
    c.drawRightString(W - 40, 38, 'CineConecta | 30 de noviembre de 2026')
    c.showPage()
    c.save()


def render(pdf, png):
    doc = pdfium.PdfDocument(str(pdf))
    assert len(doc) == 1
    doc[0].render(scale=1.5).to_pil().save(str(png))
    doc.close()


def relational():
    target = OUT / 'modelo-relacional.pdf'
    original = OUT / 'modelo-relacional-historico.pdf'
    if target.exists() and not original.exists():
        shutil.copy2(target, original)
    ddl = (ROOT / 'database/oracle/01_schema.sql').read_text(encoding='utf8')
    tables = {}
    for table, body in re.findall(r'CREATE TABLE (\w+) \((.*?)\n\);', ddl, re.S):
        tables[table] = re.findall(
            r'^\s+(\w+)\s+(INTEGER|VARCHAR2\(\d+\)|NUMBER\(\d+,\s*\d+\)|TIMESTAMP|CHAR\(\d+\))',
            body, re.M)
    assert len(tables) == 7 and sum(map(len, tables.values())) == 28
    c = page(target, 'Modelo relacional implementado',
             '7 tablas | 28 columnas NOT NULL | PK y FK del DDL Oracle | Modelo actual, no inventario histórico')
    positions = {'ACCOUNTS': (40, 970), 'PROFILES': (585, 970),
                 'DM_AGE_RATINGS': (1130, 970), 'DM_PROFILE_STATES': (1130, 755),
                 'PLANS': (40, 600), 'SUBSCRIPTIONS': (585, 600), 'PAYMENTS': (1130, 600)}
    notes = {
        'ACCOUNTS': ('UNIQUE email; UNIQUE LOWER(email).',),
        'PROFILES': ('UNIQUE (cuenta, LOWER(name)); estado A / I.',),
        'DM_AGE_RATINGS': ('Dominio permitido: 0, 7, 12, 15, 18.',),
        'DM_PROFILE_STATES': ('A: activo; I: inactivo.',),
        'PLANS': ('UNIQUE name; price >= 0; maxProfiles >= 1.',),
        'SUBSCRIPTIONS': ('endsAt > startsAt; duración exacta de 30 días.',),
        'PAYMENTS': ('UNIQUE subscriptionId y reference; amount >= 0.',)
    }
    for table, fields in tables.items():
        rows = []
        for i, (field, kind) in enumerate(fields):
            tag = 'PK' if i == 0 else ('FK' if '_' in field or field in ('maxAgeRating', 'isActive') else '  ')
            rows.append(f'{tag} {field:<29} {kind.replace(" ", "")}')
        box(c, *positions[table], 430, table, rows, notes[table], TEAL if table.startswith('DM_') else NAVY)
    connector(c, [(470, 875), (585, 875)], '1 : N', (505, 888))
    connector(c, [(470, 810), (535, 810), (535, 560), (585, 560)], '1 : N', (490, 675))
    connector(c, [(470, 490), (585, 490)], '1 : N', (505, 503))
    connector(c, [(1015, 900), (1130, 900)], 'N : 1', (1047, 913))
    connector(c, [(1015, 810), (1070, 810), (1070, 690), (1130, 690)], 'N : 1', (1080, 760))
    connector(c, [(1015, 490), (1130, 490)], '1 : 0..1', (1040, 503))
    box(c, 40, 280, 1520, 'Integridad y reglas que completan el modelo', [
        'Cada FK obliga a que exista su padre. Una compra confirmada crea una suscripción y exactamente un pago en la misma transacción.',
        'UNIQUE en PAYMENTS limita a un pago; la existencia del pago y el no solapamiento de vigencias se garantizan en el servicio transaccional.',
        'Secuencias propias: SEQ_ACCOUNTS, SEQ_PROFILES, CC_SUBSCRIPTIONS_SEQ y CC_PAYMENTS_SEQ.',
        'TIMESTAMP se interpreta en UTC. Los dominios son tablas auxiliares y no columnas redundantes de PROFILES.'
    ], color=TEAL)
    finish(c, 'Fuentes: database/oracle/01_schema.sql, 02_constraints.sql y subscriptions/01_reglas_facturacion.sql.')
    render(target, ROOT / 'target/modelo-relacional-actualizado.png')


def mongo():
    target = OUT / 'diagrama-mongo.pdf'
    c = page(target, 'Modelo documental implementado - MongoDB',
             '5 colecciones | Referencias lógicas entre motores | Azul: orden, estado de apertura y snapshots de reproducción')
    box(c, 40, 980, 440, 'viewing_sessions', [
        '_id : string', 'profileId : long -> Oracle.PROFILES',
        'subscriptionId : long -> Oracle.SUBSCRIPTIONS', 'contentId : string -> contents._id',
        'episodeId? : string -> episodes.id', 'unitKey : string',
        'contentTypeSnapshot : string', 'startedAt : date', 'endedAt? : date | null',
        'watchedSeconds : int', 'lastPositionSeconds : int',
        'endReason? : paused | finished | interrupted', 'durationSecondsSnapshot? : int',
        'completedSnapshot? : bool', 'lastEventSeq? : int', 'lastEventAt? : date',
        'open : bool? (true solo si activa)'
    ], ('Historial: no se borra ni cambia su duración por catálogo.', 'Al cerrar se elimina open; eventos con CAS por secuencia.'))
    box(c, 580, 980, 440, 'contents - campos comunes', [
        '_id : string', 'type : movie | series | documentary',
        'title, synopsis, coverUrl : string', 'releaseYear, ageRating : int',
        'genres, countries : string[]', 'audioLanguages, subtitleLanguages : string[]',
        'status : draft | published | retired', 'createdAt, updatedAt : date'
    ], ('ageRating: 0, 7, 12, 15, 18.',))
    box(c, 1120, 980, 440, 'viewing_progress', [
        '_id : ObjectId', 'profileId : long -> Oracle.PROFILES',
        'contentId : string -> contents._id', 'episodeId? : string -> episodes.id',
        'unitKey : string', 'lastPositionSeconds : int', 'completed : bool',
        'lastActivityAt : date', 'lastSessionId : string -> viewing_sessions._id',
        'lastEventSeq? : int'
    ], ('Dato derivado: recuperable desde viewing_sessions.', 'No almacena durationSeconds.'))
    box(c, 580, 680, 440, 'Variantes y documentos embebidos de contents', [
        'movie: durationSeconds, director, cast[]',
        '  cast[]: {actorName, characterName?}',
        'series: seasons[{number, description, episodes[]}]',
        '  episodes[]: {id, number, title, synopsis,',
        '               durationSeconds}',
        'documentary: durationSeconds, director, topics[]',
        '  interviewees[]?, sources[{name, url?}]?'
    ], ('Las variantes no mezclan campos exclusivos entre tipos.', 'La duración vigente vive en la raíz o en el episodio.'))
    box(c, 40, 450, 440, 'admin_users', [
        '_id : ObjectId', 'usernameNormalized : string [UNIQUE]',
        'passwordHash : string (BCrypt)', 'role : ADMIN', 'active : bool', 'createdAt : date'
    ], ('Identidad administrativa independiente de Oracle.',))
    box(c, 1120, 650, 440, 'my_list', [
        '_id : ObjectId', 'profileId : long -> Oracle.PROFILES',
        'contentId : string -> contents._id', 'addedAt : date'
    ], ('UNIQUE (profileId, contentId).',))
    box(c, 580, 350, 440, 'Referencias y reglas de progreso', [
        'unitKey = contentId o episodeId.',
        'completed al finalizar o llegar al 90 %.',
        'Eventos de una sesión: secuencia creciente.',
        'Reconciliar duración no reescribe el historial.',
        'Referencias: validadas por la aplicación.'
    ], ('? indica campo opcional o compatible con datos heredados.',), color=TEAL)
    box(c, 1120, 420, 440, 'Índices de actividad', [
        'UNIQUE (profileId, unitKey) en viewing_progress.',
        'UNIQUE (profileId, unitKey) WHERE open = true',
        '  en viewing_sessions (índice parcial).',
        'Historial: (profileId, startedAt DESC).',
        'Recuperación: profileId [, unitKey],',
        '  lastEventAt DESC, _id DESC.'
    ], ('El índice garantiza la política entre procesos distintos.',), color=TEAL)
    connector(c, [(480, 900), (580, 900)], 'contentId', (490, 914))
    connector(c, [(1120, 900), (1020, 900)], 'contentId', (1030, 914))
    connector(c, [(1120, 570), (1070, 570), (1070, 790), (1020, 790)], 'contentId', (1028, 700))
    finish(c, 'Fuentes: document/*.java; runtime/01_playback_activity.js y 02_catalog_admin.js. No implica que collMod esté desplegado.')
    render(target, OUT / 'diagrama-mongo.png')


if __name__ == '__main__':
    (ROOT / 'target').mkdir(exist_ok=True)
    relational()
    mongo()
    print('Generated relational PDF (7 tables / 28 columns), Mongo PDF and PNG.')
