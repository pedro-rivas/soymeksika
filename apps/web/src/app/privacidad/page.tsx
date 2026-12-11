/**
 * BORRADOR — AVISO DE PRIVACIDAD INTEGRAL DE SOYMEKSIKA
 *
 * ⚠️ Este texto es un borrador y DEBE ser revisado y aprobado por un abogado
 * especialista en protección de datos personales (LFPDPPP) antes del
 * lanzamiento de la app. No lo publiques como definitivo sin esa revisión.
 *
 * Pendientes antes de lanzar:
 *  - Sustituir todos los marcadores entre corchetes: [RAZÓN SOCIAL],
 *    [DOMICILIO], [RFC], [FECHA DE ÚLTIMA ACTUALIZACIÓN], etc.
 *  - Confirmar con el abogado la autoridad de protección de datos vigente y
 *    los plazos de respuesta ARCO conforme a la ley aplicable.
 *  - Confirmar plazos reales de conservación y la región de los servidores
 *    de cada proveedor (Firebase/Google, Vercel).
 *  - Quitar el aviso de "borrador" y el `robots: noindex` de los metadatos.
 */
import type { Metadata } from "next";
import type { ReactNode } from "react";

export const metadata: Metadata = {
  title: "Aviso de privacidad | Soy Meksika",
  description:
    "Aviso de privacidad integral de SoyMeksika: qué datos personales recabamos, para qué los usamos y cómo ejercer tus derechos ARCO.",
  // Borrador: no indexar hasta que el texto haya sido revisado por un abogado.
  robots: { index: false, follow: true },
};

const CONTACT_EMAIL = "hola@soymeksika.com";

function Section({
  id,
  title,
  children,
}: {
  id: string;
  title: string;
  children: ReactNode;
}) {
  return (
    <section
      id={id}
      aria-labelledby={`${id}-title`}
      className="scroll-mt-6 rounded-2xl border border-zinc-200 bg-white p-5 shadow-sm sm:p-6"
    >
      <h2
        id={`${id}-title`}
        className="text-lg font-semibold tracking-tight text-zinc-900"
      >
        {title}
      </h2>
      <div className="mt-3 flex flex-col gap-3 text-sm leading-relaxed text-zinc-700 [&_li]:pl-1 [&_ol]:list-decimal [&_ol]:space-y-1.5 [&_ol]:pl-5 [&_strong]:font-semibold [&_strong]:text-zinc-900 [&_ul]:list-disc [&_ul]:space-y-1.5 [&_ul]:pl-5">
        {children}
      </div>
    </section>
  );
}

function Placeholder({ children }: { children: ReactNode }) {
  return (
    <mark className="rounded bg-amber-100 px-1 font-mono text-[0.85em] text-amber-900">
      {children}
    </mark>
  );
}

function Email() {
  return (
    <a
      href={`mailto:${CONTACT_EMAIL}`}
      className="font-medium text-zinc-900 underline underline-offset-2 hover:text-zinc-600"
    >
      {CONTACT_EMAIL}
    </a>
  );
}

function ExternalLink({ href, children }: { href: string; children: ReactNode }) {
  return (
    <a
      href={href}
      target="_blank"
      rel="noopener noreferrer"
      className="underline underline-offset-2 hover:text-zinc-900"
    >
      {children}
    </a>
  );
}

const TOC = [
  ["responsable", "1. Identidad y domicilio del responsable"],
  ["datos", "2. Datos personales que recabamos"],
  ["finalidades", "3. Finalidades del tratamiento"],
  ["encargados", "4. Proveedores, remisiones y transferencias"],
  ["arco", "5. Derechos ARCO"],
  ["revocacion", "6. Revocación del consentimiento y limitación del uso"],
  ["eliminar-cuenta", "7. Eliminar tu cuenta"],
  ["menores", "8. Menores de edad"],
  ["publicidad", "9. Publicidad y verificación del dispositivo"],
  ["cookies", "10. Cookies y tecnologías similares en el sitio web"],
  ["seguridad", "11. Conservación y seguridad"],
  ["cambios", "12. Cambios a este aviso"],
] as const;

export default function PrivacidadPage() {
  return (
    <main lang="es-MX" className="min-h-screen bg-zinc-50 text-zinc-900">
      <div className="mx-auto flex w-full max-w-3xl flex-col gap-6 px-4 py-8 sm:py-12">
        <div
          role="note"
          className="rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-900"
        >
          <p className="font-semibold">Borrador — pendiente de revisión legal</p>
          <p className="mt-1">
            Este aviso de privacidad es un borrador y debe ser revisado por un
            abogado antes del lanzamiento de la app. Los datos marcados{" "}
            <Placeholder>[ASÍ]</Placeholder> se completarán en la versión
            final.
          </p>
        </div>

        <header>
          <p className="text-xs font-medium uppercase tracking-wide text-zinc-500">
            SoyMeksika
          </p>
          <h1 className="text-2xl font-semibold tracking-tight sm:text-3xl">
            Aviso de privacidad integral
          </h1>
          <p className="mt-2 text-sm text-zinc-600">
            Última actualización:{" "}
            <Placeholder>[FECHA DE ÚLTIMA ACTUALIZACIÓN]</Placeholder>
          </p>
          <p className="mt-4 text-sm leading-relaxed text-zinc-700">
            En SoyMeksika respetamos tu privacidad. Este aviso explica qué datos
            personales recabamos a través de la app SoyMeksika para Android y
            del sitio web soymeksika.com, para qué los usamos, con quién los
            compartimos y cómo puedes ejercer tus derechos, conforme a la Ley
            Federal de Protección de Datos Personales en Posesión de los
            Particulares (LFPDPPP), su Reglamento y demás normativa aplicable.
          </p>
        </header>

        <nav
          aria-label="Contenido"
          className="rounded-2xl border border-zinc-200 bg-white p-5 shadow-sm"
        >
          <h2 className="text-sm font-semibold uppercase tracking-wide text-zinc-500">
            Contenido
          </h2>
          <ol className="mt-3 grid gap-1.5 text-sm sm:grid-cols-2">
            {TOC.map(([id, label]) => (
              <li key={id}>
                <a
                  href={`#${id}`}
                  className="text-zinc-700 underline-offset-2 hover:text-zinc-900 hover:underline"
                >
                  {label}
                </a>
              </li>
            ))}
          </ol>
        </nav>

        <Section id="responsable" title="1. Identidad y domicilio del responsable">
          <p>
            El responsable del tratamiento de tus datos personales es{" "}
            <Placeholder>[RAZÓN SOCIAL]</Placeholder>, con RFC{" "}
            <Placeholder>[RFC]</Placeholder>, que opera la marca SoyMeksika
            (en adelante, &quot;SoyMeksika&quot;, &quot;nosotros&quot;), con
            domicilio en <Placeholder>[DOMICILIO]</Placeholder>.
          </p>
          <p>
            Para cualquier asunto relacionado con este aviso o con tus datos
            personales, puedes escribirnos a <Email />.
          </p>
        </Section>

        <Section id="datos" title="2. Datos personales que recabamos">
          <p>
            Recabamos los siguientes datos cuando usas la app o el sitio web.
            Algunos nos los das tú directamente y otros se generan
            automáticamente al jugar:
          </p>
          <ul>
            <li>
              <strong>Datos de identificación y contacto:</strong> el correo
              electrónico de la cuenta de Google con la que inicias sesión, que
              usamos para crear tu cuenta e identificarte. No recibimos tu
              contraseña de Google.
            </li>
            <li>
              <strong>Datos de perfil:</strong> el apodo (nickname) que elijas,
              que es <strong>público</strong> y aparece en las tablas de
              posiciones, y, de forma opcional, el estado de la República en el
              que vives.
            </li>
            <li>
              <strong>Datos de juego:</strong> partidas (rondas) jugadas,
              número de toques (taps), puntajes, eventos en los que participas,
              posiciones en las tablas e insignias digitales obtenidas.
            </li>
            <li>
              <strong>Datos de integridad del dispositivo:</strong> el
              resultado (veredicto) de verificaciones automáticas que indican si
              la app es auténtica y se ejecuta en un dispositivo confiable, así
              como señales técnicas de las partidas que nos ayudan a detectar
              trampas.
            </li>
            <li>
              <strong>Datos publicitarios:</strong> el identificador de
              publicidad de tu dispositivo (ID de publicidad de Android) e
              información sobre los anuncios con recompensa que ves.
            </li>
            <li>
              <strong>Datos técnicos:</strong> dirección IP, modelo y sistema
              operativo del dispositivo, versión de la app, fecha y hora de
              acceso y registros de errores.
            </li>
          </ul>
          <p>
            <strong>No recabamos datos personales sensibles</strong> (como
            origen étnico, estado de salud, creencias religiosas u orientación
            sexual) ni datos financieros o bancarios. No te pedimos tu nombre
            real ni tu ubicación precisa; tu correo solo nos llega a través de
            tu cuenta de Google al iniciar sesión, y no lo mostramos a nadie.
          </p>
        </Section>

        <Section id="finalidades" title="3. Finalidades del tratamiento">
          <p>
            <strong>Finalidades primarias</strong> (necesarias para darte el
            servicio):
          </p>
          <ol>
            <li>Crear y administrar tu cuenta, y verificar tu identidad al iniciar sesión.</li>
            <li>
              Permitirte participar en los eventos de juego por tiempo
              limitado y registrar tus partidas y puntajes.
            </li>
            <li>
              Mostrar tablas de posiciones (generales y, si lo indicas, por
              estado) con tu apodo y puntaje.
            </li>
            <li>Otorgar las insignias digitales que ganes.</li>
            <li>
              Prevenir, detectar y sancionar trampas, fraude, abuso o uso no
              autorizado de la app, incluida la verificación de integridad del
              dispositivo, para que las competencias sean justas.
            </li>
            <li>Mostrar anuncios con recompensa que tú eliges ver.</li>
            <li>
              Atender tus solicitudes, dudas y el ejercicio de tus derechos, y
              cumplir obligaciones legales.
            </li>
            <li>Mantener la seguridad y el funcionamiento técnico de la app y el sitio.</li>
          </ol>
          <p>
            <strong>Finalidades secundarias</strong> (no son necesarias para el
            servicio, pero nos ayudan a darte una mejor experiencia):
          </p>
          <ol>
            <li>
              Enviarte notificaciones sobre nuevos eventos, recordatorios y
              novedades de SoyMeksika.
            </li>
          </ol>
          <p>
            Si no deseas que tus datos se usen para las finalidades
            secundarias, puedes desactivar las notificaciones en cualquier
            momento desde la configuración de tu dispositivo o escribirnos a{" "}
            <Email />. Negarte a las finalidades secundarias no afecta tu
            acceso a la app ni a los eventos.
          </p>
        </Section>

        <Section id="encargados" title="4. Proveedores, remisiones y transferencias">
          <p>
            Para operar la app y el sitio usamos proveedores tecnológicos que
            tratan datos personales por cuenta nuestra (encargados), únicamente
            para las finalidades de este aviso y bajo obligaciones de
            confidencialidad y seguridad. Algunos de estos proveedores
            almacenan información en servidores ubicados fuera de México,
            principalmente en Estados Unidos.
          </p>
          <div className="overflow-hidden rounded-xl border border-zinc-200">
            <table className="w-full text-left text-sm">
              <thead className="bg-zinc-50 text-xs uppercase tracking-wide text-zinc-500">
                <tr>
                  <th scope="col" className="px-3 py-2 font-medium">Proveedor</th>
                  <th scope="col" className="px-3 py-2 font-medium">Para qué</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-zinc-100 align-top">
                <tr>
                  <td className="px-3 py-2 font-medium text-zinc-900">Google (Firebase Authentication)</td>
                  <td className="px-3 py-2">
                    Inicio de sesión con tu cuenta de Google. Google nos comparte
                    tu correo y un identificador de cuenta; el tratamiento que
                    Google hace de tu cuenta se rige por su propio aviso de
                    privacidad.
                  </td>
                </tr>
                <tr>
                  <td className="px-3 py-2 font-medium text-zinc-900">Google (Firebase Analytics)</td>
                  <td className="px-3 py-2">
                    Estadísticas de uso de la app (pantallas visitadas,
                    partidas jugadas, pasos del registro) para mejorar el juego.
                    Usa un identificador de la instalación, no tu correo.
                  </td>
                </tr>
                <tr>
                  <td className="px-3 py-2 font-medium text-zinc-900">Google (Firebase Crashlytics)</td>
                  <td className="px-3 py-2">
                    Reportes de errores y cierres inesperados de la app, con
                    datos técnicos del dispositivo, para corregir fallas.
                  </td>
                </tr>
                <tr>
                  <td className="px-3 py-2 font-medium text-zinc-900">Google (Firebase Cloud Messaging)</td>
                  <td className="px-3 py-2">
                    Envío de notificaciones (por ejemplo, cuando empieza un
                    evento), solo si las activas.
                  </td>
                </tr>
                <tr>
                  <td className="px-3 py-2 font-medium text-zinc-900">Google (Cloud Firestore)</td>
                  <td className="px-3 py-2">
                    Base de datos donde guardamos tu perfil, partidas, puntajes,
                    eventos a los que te inscribes e insignias.
                  </td>
                </tr>
                <tr>
                  <td className="px-3 py-2 font-medium text-zinc-900">Vercel</td>
                  <td className="px-3 py-2">
                    Alojamiento del sitio web y de los servicios del servidor.
                  </td>
                </tr>
                <tr>
                  <td className="px-3 py-2 font-medium text-zinc-900">Google (AdMob)</td>
                  <td className="px-3 py-2">
                    Mostrar anuncios con recompensa en la app.
                  </td>
                </tr>
                <tr>
                  <td className="px-3 py-2 font-medium text-zinc-900">
                    Google (Play Integrity)
                  </td>
                  <td className="px-3 py-2">
                    Verificar que la app y el dispositivo son auténticos para
                    prevenir trampas.
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <p>
            En el caso de la publicidad, Google puede tratar el identificador
            de publicidad y otros datos conforme a su propia política de
            privacidad, que puedes consultar en{" "}
            <ExternalLink href="https://policies.google.com/privacy?hl=es-419">
              policies.google.com/privacy
            </ExternalLink>
            .
          </p>
          <p>
            <strong>No vendemos tus datos personales.</strong> Fuera de los
            proveedores anteriores, solo compartiremos tus datos cuando la ley
            lo exija o lo permita sin tu consentimiento, por ejemplo, para
            atender requerimientos de autoridades competentes o para proteger
            nuestros derechos en un procedimiento legal. No realizamos
            transferencias que requieran tu consentimiento; si en el futuro
            fuera necesario, te lo pediremos antes.
          </p>
        </Section>

        <Section id="arco" title="5. Derechos ARCO">
          <p>
            Tienes derecho a <strong>Acceder</strong> a tus datos personales y
            conocer cómo los tratamos; a <strong>Rectificarlos</strong> si
            están desactualizados, son inexactos o incompletos; a{" "}
            <strong>Cancelarlos</strong> cuando consideres que no se usan
            conforme a la ley; y a <strong>Oponerte</strong> a su uso para
            fines específicos. Estos son los derechos ARCO.
          </p>
          <p>
            Para ejercerlos, envía una solicitud a <Email /> con el asunto
            &quot;Derechos ARCO&quot;, que incluya:
          </p>
          <ol>
            <li>Tu nombre y el correo de Google asociado a tu cuenta.</li>
            <li>
              Un medio para comunicarte la respuesta (por ejemplo, un correo
              electrónico).
            </li>
            <li>
              Un documento que acredite tu identidad o, en su caso, la de tu
              representante legal (y el documento que acredite la
              representación).
            </li>
            <li>
              La descripción clara de los datos y del derecho que quieres
              ejercer.
            </li>
            <li>
              En caso de rectificación, las modificaciones que solicitas y, si
              aplica, documentos que las respalden.
            </li>
          </ol>
          <p>
            Te responderemos en un plazo máximo de 20 días hábiles a partir de
            que recibamos tu solicitud completa, y, si resulta procedente, la
            haremos efectiva dentro de los 15 días hábiles siguientes. Estos
            plazos podrán ampliarse una sola vez por un periodo igual cuando
            las circunstancias lo justifiquen. El ejercicio de tus derechos ARCO
            es gratuito.
          </p>
          <p>
            Puedes cambiar tu apodo y tu estado directamente desde la pantalla
            Perfil de la app.
          </p>
          <p>
            Si consideras que tu derecho a la protección de datos ha sido
            vulnerado, puedes acudir ante la autoridad competente en materia de
            protección de datos personales.
          </p>
        </Section>

        <Section
          id="revocacion"
          title="6. Revocación del consentimiento y limitación del uso"
        >
          <p>
            Puedes revocar en cualquier momento el consentimiento que nos diste
            para tratar tus datos, siguiendo el mismo procedimiento de la
            sección de derechos ARCO. Ten en cuenta que, si revocas el
            consentimiento para las finalidades primarias, no podremos seguir
            dándote el servicio, por lo que tendríamos que eliminar tu cuenta.
          </p>
          <p>
            Para limitar el uso o divulgación de tus datos puedes: desactivar
            las notificaciones de la app en la configuración de tu dispositivo,
            restablecer o eliminar tu ID de publicidad (ver sección 9), o
            escribirnos a <Email />.
          </p>
        </Section>

        <Section id="eliminar-cuenta" title="7. Eliminar tu cuenta">
          <p>Puedes eliminar tu cuenta y tus datos personales de dos formas:</p>
          <ul>
            <li>
              <strong>Desde la app:</strong> entra a{" "}
              <strong>Perfil → Eliminar cuenta</strong> y confirma. Tu cuenta y
              tus datos se eliminan de inmediato: tu perfil, tu apodo, tus
              dispositivos registrados y los tokens de notificaciones, y tus
              inscripciones a eventos. En las tablas de posiciones, tu apodo se
              reemplaza por &quot;jugador eliminado&quot;.
            </li>
            <li>
              <strong>Por correo, si no puedes entrar a la app:</strong>{" "}
              escribe a <Email /> desde el correo de Google asociado a tu
              cuenta, con el asunto &quot;Eliminar mi cuenta&quot;, y pide que
              la eliminemos. Podremos pedirte información adicional para
              confirmar que la cuenta es tuya. Procesaremos tu solicitud dentro
              del plazo indicado abajo.
            </li>
          </ul>
          <p>
            Podemos conservar información estadística agregada o anonimizada
            que ya no te identifique, así como los datos que estemos obligados a
            guardar por ley o que sean necesarios para prevenir fraude,
            únicamente durante el plazo necesario y bloqueados para cualquier
            otro uso. El plazo para completar la eliminación solicitada por
            correo es de <Placeholder>[PLAZO, p. ej. 30 días]</Placeholder>.
          </p>
        </Section>

        <Section id="menores" title="8. Menores de edad">
          <p>
            SoyMeksika está dirigida a personas de <strong>13 años o más</strong>.
            No permitimos que menores de 13 años creen una cuenta ni recabamos
            intencionalmente sus datos. Si eres menor de 18 años, debes usar la
            app con el conocimiento y la autorización de tu madre, padre o
            tutor.
          </p>
          <p>
            Si eres madre, padre o tutor y crees que un menor de 13 años nos dio
            sus datos, escríbenos a <Email /> y eliminaremos la cuenta y su
            información.
          </p>
          <p>
            La app no ofrece premios en efectivo ni artículos físicos: las
            recompensas son únicamente insignias digitales dentro del juego.
          </p>
        </Section>

        <Section id="publicidad" title="9. Publicidad y verificación del dispositivo">
          <p>
            La app muestra <strong>anuncios con recompensa</strong> de Google
            AdMob, que solo ves si decides verlos. Para mostrarlos, AdMob usa el
            ID de publicidad de tu dispositivo. Puedes restablecer o eliminar
            este identificador, o desactivar la personalización de anuncios,
            desde la configuración de Android (normalmente en{" "}
            <strong>Configuración → Google → Anuncios</strong> o{" "}
            <strong>Configuración → Privacidad → Anuncios</strong>, según tu
            dispositivo).
          </p>
          <p>
            Para mantener competencias justas, la app usa la API Play Integrity
            de Google, que nos indica si la app es la versión original y si se
            ejecuta en un dispositivo confiable. Solo guardamos el resultado de
            esa verificación, que puede usarse para invalidar puntajes o
            suspender cuentas que hagan trampa.
          </p>
        </Section>

        <Section id="cookies" title="10. Cookies y tecnologías similares en el sitio web">
          <p>
            El sitio web soymeksika.com usa Vercel Web Analytics para obtener
            estadísticas agregadas de visitas (por ejemplo, páginas vistas,
            país y tipo de dispositivo). Esta herramienta no utiliza cookies
            para identificarte ni para seguirte en otros sitios.
          </p>
          <p>
            Si en el futuro el sitio utiliza cookies o tecnologías similares
            (por ejemplo, para iniciar sesión), lo indicaremos aquí junto con la
            forma de deshabilitarlas. En general, puedes bloquear o eliminar
            cookies desde la configuración de tu navegador.
          </p>
        </Section>

        <Section id="seguridad" title="11. Conservación y seguridad">
          <p>
            Conservamos tus datos mientras tu cuenta esté activa y, después,
            solo durante el tiempo necesario para cumplir las finalidades de
            este aviso y nuestras obligaciones legales. Aplicamos medidas de
            seguridad administrativas, técnicas y físicas para proteger tus
            datos contra daño, pérdida, alteración, destrucción o uso, acceso o
            tratamiento no autorizado, como conexiones cifradas y controles de
            acceso.
          </p>
        </Section>

        <Section id="cambios" title="12. Cambios a este aviso">
          <p>
            Podemos actualizar este aviso por cambios legales, en nuestros
            servicios o en nuestras prácticas. Publicaremos la versión vigente
            en{" "}
            <a
              href="https://soymeksika.com/privacidad"
              className="underline underline-offset-2 hover:text-zinc-900"
            >
              soymeksika.com/privacidad
            </a>{" "}
            con su fecha de última actualización. Si los cambios son
            relevantes (por ejemplo, nuevas finalidades o transferencias que
            requieran tu consentimiento), también te avisaremos dentro de la app
            antes de que entren en vigor.
          </p>
        </Section>

        <footer className="pb-4 text-center text-xs text-zinc-500">
          ¿Dudas sobre tu privacidad? Escríbenos a <Email />.
        </footer>
      </div>
    </main>
  );
}
