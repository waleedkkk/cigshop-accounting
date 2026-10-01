import html2canvas from 'html2canvas'
import { jsPDF } from 'jspdf'

export async function exportToPDF(elementId, filename = 'report') {
  const element = document.getElementById(elementId)
  if (!element) return

  const btn = element.querySelector('[data-no-print]')
  if (btn) btn.style.display = 'none'

  try {
    const canvas = await html2canvas(element, {
      scale: 2,
      useCORS: true,
      backgroundColor: '#ffffff',
      scrollY: -window.scrollY,
    })

    const imgData = canvas.toDataURL('image/png')
    const imgWidth = 210
    const pageHeight = 297
    const imgHeight = (canvas.height * imgWidth) / canvas.width

    const pdf = new jsPDF('p', 'mm', 'a4')
    let heightLeft = imgHeight
    let position = 0

    pdf.addImage(imgData, 'PNG', 0, position, imgWidth, imgHeight)
    heightLeft -= pageHeight

    while (heightLeft > 0) {
      position = heightLeft - imgHeight
      pdf.addPage()
      pdf.addImage(imgData, 'PNG', 0, position, imgWidth, imgHeight)
      heightLeft -= pageHeight
    }

    pdf.save(`${filename}-${new Date().toISOString().split('T')[0]}.pdf`)
  } finally {
    if (btn) btn.style.display = ''
  }
}

export async function exportElementAsPNG(elementId, filename = 'screenshot') {
  const element = document.getElementById(elementId)
  if (!element) return

  const canvas = await html2canvas(element, { scale: 2, useCORS: true, backgroundColor: '#ffffff' })
  const link = document.createElement('a')
  link.download = `${filename}-${new Date().toISOString().split('T')[0]}.png`
  link.href = canvas.toDataURL()
  link.click()
}
