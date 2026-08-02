import AxeBuilder from '@axe-core/playwright'

const WCAG_TAGS = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']

export async function auditPage(page, name) {
  const results = await new AxeBuilder({ page }).withTags(WCAG_TAGS).analyze()
  if (results.violations.length === 0) return ''

  const details = results.violations.map((violation) => {
    const nodes = violation.nodes
      .slice(0, 5)
      .map((node) => `${node.target.join(' ')}: ${node.failureSummary}`)
      .join('\n    ')
    return `${violation.id} (${violation.impact}): ${violation.help}\n    ${nodes}`
  })
  return `${name} accessibility violations:\n${details.join('\n')}`
}
