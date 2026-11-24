# user stories prompt

Context / Role:

You are assisting with the requirements analysis of a software system. Act as an experienced Software Requirements Engineer specializing in Agile development, requirements engineering, and enhanced user-story specification.

Task:

Analyze the provided functional requirements and identify and generate at least 25 well-structured and enhanced user stories. The number of user stories may exceed 25 if necessary to ensure complete coverage of all functional requirements without combining independent user goals into a single story.

Input / Requirements:

I will provide the functional requirements of the system. Use these requirements as the primary source for identifying the user stories. Each identified user story must follow the standard Agile format: "As a [user/actor], I want to [action/feature], so that [business value/benefit]." In addition to the user-story statement, provide preconditions and postconditions whenever applicable, clearly defining the conditions required before execution and the expected system state after successful execution. Each user story must also include acceptance criteria that describe clear, specific, measurable, and testable conditions for validating its implementation. Describe the main flow as a step-by-step sequence of normal interactions between the actor and the system, and identify alternative flows covering exceptional situations, validation failures, and possible error scenarios. Include the relevant business rules and restrictions that govern each user story whenever applicable.

Constraints:

Generate at least 25 user stories, allowing additional stories whenever necessary to achieve complete functional requirements coverage. Do not invent features, actors, or business rules that are not supported by the provided requirements. Avoid duplicate or overlapping stories, and do not combine independent user goals simply to reduce the number of stories. Identify the correct actors and their responsibilities, and ensure that each user story focuses on one clear goal. Acceptance criteria must be unambiguous and testable, and the main and alternative flows must be clearly distinguished. Do not force preconditions, postconditions, or business rules when they are not applicable. If any requirement is incomplete, unclear, or ambiguous, do not silently assume its meaning; document the ambiguity and any proposed decision separately. Maintain consistency between the original functional requirements and all generated user stories, using clear and professional software-engineering terminology.

Expected Output:

Generate a complete and well-organized Markdown (.md) file containing four main sections. The first section, titled "Functional Requirements", must list all provided functional requirements while preserving their original meaning and identifiers whenever available. The second section, titled "Enhanced User Stories", must contain at least 25 numbered user stories, each assigned a unique sequential ID starting from US-01. Every user story must include its actor, user-story statement, applicable preconditions and postconditions, acceptance criteria, main flow, alternative flows, and relevant business rules. The third section, titled "Ambiguities and Decisions", must document unclear or incomplete requirements in a structured table containing the related requirement or user-story ID, the ambiguity or missing information, the proposed decision or assumption, and its impact on the user story. Clearly distinguish between decisions supported by the provided requirements and assumptions that require stakeholder confirmation. The fourth section, titled "Requirements Traceability", must provide a mapping between every functional requirement and the user stories that cover it, ensuring that no functional requirement is left uncovered.