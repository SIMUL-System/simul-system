/**
 * Os módulos do front importam arquivos sem a extensão (ex.: './texto'),
 * como o Vite aceita. O Node exige a extensão; este gancho tenta ".js"
 * quando um import relativo não é encontrado. Só é usado pelo "npm test".
 */
export async function resolve(especificador, contexto, proximo) {
  try {
    return await proximo(especificador, contexto)
  } catch (erro) {
    const relativo = especificador.startsWith('./') || especificador.startsWith('../')

    if (erro?.code === 'ERR_MODULE_NOT_FOUND' && relativo && !especificador.endsWith('.js')) {
      return proximo(`${especificador}.js`, contexto)
    }

    throw erro
  }
}
